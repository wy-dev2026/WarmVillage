package com.community.servlet;

import com.community.dao.ElderlyDao;
import com.community.dao.FallEventDao;
import com.community.dao.GuardianDao;
import com.community.dao.UserDao;
import com.community.engine.FallDetector;
import com.community.engine.JudgmentEngine;
import com.community.engine.ResponsePathEngine;
import com.community.entity.CallRecord;
import com.community.entity.Elderly;
import com.community.entity.EmergencyTicket;
import com.community.entity.FallEvent;
import com.community.entity.FamilyContact;
import com.community.entity.ResponseEvent;
import com.community.entity.User;
import com.community.gateway.AlertHub;
import com.community.gateway.SmsGateway;
import com.community.util.BaiduVisionUtil;
import com.community.util.JsonUtil;
import com.community.util.WebUtil;
import org.json.JSONArray;
import org.json.JSONObject;

import javax.imageio.ImageIO;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.UUID;

/**
 * AI 跌倒检测：加速度触发 + 百度云视觉核验的双校验闭环。
 *
 * POST /api/guardian/fall-verify  老人端抓拍后提交，两路结果对撞：
 *   疑似跌倒 + 照片躺卧  -> 真摔倒，路径 B：生成急救工单 + L4 事件（不自动拨 120）
 *   疑似跌倒 + 照片站立  -> 疑似误报，留档并派网格员 15 分钟内上门核实
 *   疑似跌倒 + 未识别人  -> 异常，A 链变体「直派三级」：网格员 15 分钟内上门
 *   未触发   + 照片躺卧  -> 正常躺卧（如睡觉/休息），不告警
 * POST /api/guardian/fall-verify-sensor  安卓前台服务传感器版：失重瞬间静默抓拍 + 加速度三步判定
 *   照片与加速度交叉核验（无照片时回退为仅加速度确认），疑似跌倒经 10 秒倒计时未取消后提交
 * POST /api/guardian/fall-events  {action:'ack'} 管理端标记已处理
 * GET  /api/guardian/fall-events  管理端每 3 秒轮询新警报
 */
@WebServlet({"/api/guardian/fall-verify", "/api/guardian/fall-verify-sensor", "/api/guardian/fall-events"})
public class FallVerifyServlet extends BaseServlet {

    private final FallEventDao fallDao = new FallEventDao();
    private final GuardianDao guardianDao = new GuardianDao();
    private final ElderlyDao elderlyDao = new ElderlyDao();
    private final UserDao userDao = new UserDao();
    private final ResponsePathEngine responseEngine = new ResponsePathEngine();

    private String apiKey = "";
    private String secretKey = "";

    @Override
    public void init() {
        // 优先使用视觉专用的密钥，未配置时回落到通用 baidu.* 配置
        apiKey = cfg("vision.apiKey", cfg("baidu.apiKey", ""));
        secretKey = cfg("vision.secretKey", cfg("baidu.secretKey", ""));
    }

    private String cfg(String key, String def) {
        String v = com.community.util.ConfigUtil.get(getServletContext(), key);
        return v == null || v.trim().isEmpty() ? def : v.trim();
    }

    // ==================== 提交核验 ====================

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireLogin(req, resp)) {
            return;
        }
        if ("/api/guardian/fall-verify-sensor".equals(req.getServletPath())) {
            verifySensor(req, resp);
            return;
        }
        if (!"/api/guardian/fall-events".equals(req.getServletPath())) {
            verify(req, resp);
            return;
        }
        if (!requireRole(req, resp, "ADMIN", "GRID")) {
            return;
        }
        JSONObject b = WebUtil.readJson(req);
        long id = b.optLong("id", 0);
        if (id <= 0) {
            fail(resp, 400, "缺少事件 id");
            return;
        }
        FallEvent f = fallDao.findById(id);
        if (f == null) {
            fail(resp, 404, "跌倒事件不存在");
            return;
        }
        fallDao.markHandled(id, currentUser(req).id, b.optString("result", "已查看处理"));
        AlertHub.getInstance().broadcastSummary();
        ok(resp, "已标记处理");
    }

    private void verify(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        WebUtil.UserBrief u = currentUser(req);
        boolean staff = "ADMIN".equals(u.role) || "GRID".equals(u.role);
        JSONObject b = WebUtil.readJson(req);

        // 1. 定位老人档案：家属/老人只能操作本人关联档案
        Long elderlyId = b.optLong("elderlyId", 0);
        Elderly elderly;
        if (staff) {
            elderly = elderlyDao.findById(elderlyId);
        } else if ("ELDER".equals(u.role) || "FAMILY".equals(u.role)) {
            List<Long> scope = linkedElderlyIds(u);
            if (elderlyId <= 0 && !scope.isEmpty()) {
                elderlyId = scope.get(0);
            }
            if (!scope.contains(elderlyId)) {
                fail(resp, 403, "未找到与您关联的老人档案，请联系社区网格员");
                return;
            }
            elderly = elderlyDao.findById(elderlyId);
        } else {
            fail(resp, 403, "无权提交跌倒检测");
            return;
        }
        if (elderly == null) {
            fail(resp, 400, "老人档案不存在");
            return;
        }

        // 2. 解析并保存抓拍照片
        byte[] image;
        try {
            image = decodeImage(b.optString("imageBase64", ""));
        } catch (IllegalArgumentException e) {
            fail(resp, 400, "图片数据无法解析");
            return;
        }
        if (image == null || image.length == 0) {
            fail(resp, 400, "请提供抓拍图片");
            return;
        }
        if (image.length > 6 * 1024 * 1024) {
            fail(resp, 400, "图片过大，请重新抓拍");
            return;
        }
        String photoUrl = savePhoto(req, image);
        int[] size = imageSize(image);

        // 3. 视觉核验：百度云关键点 -> 几何判定
        BaiduVisionUtil.Vision vision;
        String visionError = "";
        try {
            vision = BaiduVisionUtil.analyze(image, size[0], size[1], apiKey, secretKey);
        } catch (Exception e) {
            // 密钥未开通服务/额度用尽/网络异常时，回退模拟识别，保证演示不中断
            visionError = "百度云调用失败（" + e.getMessage() + "），本次已回退模拟识别";
            try {
                vision = BaiduVisionUtil.analyze(image, size[0], size[1], "", "");
            } catch (Exception ignored) {
                fail(resp, 502, "视觉识别失败：" + e.getMessage());
                return;
            }
        }
        FallDetector.Verdict verdict = FallDetector.detect(vision.person, size[0], size[1]);

        // 4. 双校验 + 报警
        boolean motion = b.optBoolean("motionFall", false);
        boolean lying = "躺卧".equals(verdict.posture);
        boolean standing = "站立/坐姿".equals(verdict.posture);

        String verifyResult;
        String status;
        String message;
        Long ticketId = null;
        Long eventId = null;

        if (motion && lying) {
            verifyResult = "真摔倒";
            status = "已报警";
            String reason = "AI 跌倒检测：加速度异常 + 视觉确认躺卧（" + verdict.reason + "）";
            CallRecord call = new CallRecord();
            call.elderlyId = elderly.getId();
            call.callNo = "FALL" + System.currentTimeMillis();
            call.startTime = new Date();
            call.attempt = 1;
            call.answerType = "跌倒检测";
            call.asrText = "AI 跌倒检测：加速度异常 + 视觉确认躺卧，传感器上报";
            call.judgedStatus = "待判定";
            long callId = guardianDao.addCall(call);
            call.id = callId;
            JudgmentEngine.Result jr = new JudgmentEngine.Result(
                    JudgmentEngine.LEVEL_EMERGENCY, JudgmentEngine.ST_EMERGENCY, "B", reason);
            String chainMsg = responseEngine.startChain(call, elderly, jr);
            guardianDao.updateJudged(callId, JudgmentEngine.ST_EMERGENCY, JudgmentEngine.LEVEL_EMERGENCY);
            List<EmergencyTicket> tickets = guardianDao.listTickets(elderly.getId(), 1, 1);
            if (!tickets.isEmpty()) {
                ticketId = tickets.get(0).getId();
            }
            message = "已确认真摔倒：已生成急救工单（id=" + (ticketId == null ? "—" : ticketId)
                    + "）并通知社区管理员与网格员，是否拨打 120 由社区管理员决策。" + chainMsg;
        } else if (motion && standing) {
            verifyResult = "疑似误报";
            status = "待核实";
            eventId = dispatchGrid(elderly, "AI 跌倒检测：加速度异常但照片显示" + verdict.posture + "，疑似误报，请上门核实");
            message = "加速度异常但照片显示" + verdict.posture + "，判定为疑似误报，已留档并派网格员 15 分钟内上门核实。";
        } else if (motion && !standing && !lying) {
            verifyResult = "异常";
            status = "待核实";
            eventId = dispatchGrid(elderly, "AI 跌倒检测：加速度异常但视觉未识别到人体，请上门核实");
            message = "加速度异常但画面未能识别人体，已按异常直派网格员 15 分钟内上门核实。";
        } else if (!motion && lying) {
            verifyResult = "正常躺卧";
            status = "已排除";
            message = "加速度未触发跌倒，视觉显示躺卧，判定为正常躺卧（如睡觉/休息），不告警。";
        } else {
            verifyResult = "正常";
            status = "已排除";
            message = "未检测到跌倒（加速度正常，照片显示" + verdict.posture + "）。";
        }

        // 5. 落库
        FallEvent f = new FallEvent();
        f.elderlyId = elderly.getId();
        f.motionFall = motion ? 1 : 0;
        f.visionPosture = verdict.posture;
        f.visionMock = vision.mock ? 1 : 0;
        f.torsoAngle = verdict.angle;
        f.hipRatio = verdict.hipRatio;
        f.verifyResult = verifyResult;
        f.status = status;
        f.photoUrl = photoUrl;
        f.ticketId = ticketId;
        f.eventId = eventId;
        f.handled = 0;
        long id = fallDao.add(f);
        f.id = id;
        AlertHub.getInstance().publishFall(f, message, withContext(req, photoUrl));

        JSONObject data = new JSONObject();
        data.put("id", id);
        data.put("elderlyId", elderly.getId());
        data.put("elderlyName", elderly.getName());
        data.put("address", elderly.getAddress() == null ? "" : elderly.getAddress());
        data.put("motionFall", motion);
        data.put("visionPosture", verdict.posture);
        data.put("visionMock", vision.mock);
        data.put("visionSource", vision.source);
        data.put("visionError", visionError);
        data.put("detectReason", verdict.reason);
        data.put("torsoAngle", verdict.angle);
        data.put("hipRatio", verdict.hipRatio);
        data.put("verifyResult", verifyResult);
        data.put("status", status);
        data.put("ticketId", ticketId == null ? JSONObject.NULL : ticketId);
        data.put("eventId", eventId == null ? JSONObject.NULL : eventId);
        data.put("photoUrl", withContext(req, photoUrl));
        data.put("message", message);
        okData(resp, data);
    }

    /**
     * 传感器版核验：锁屏前台服务通过加速度三步判定（自由落体→撞击→静止）并经过 10 秒防误报倒计时后上报。
     * 手机端在失重瞬间（g<2.5）静默抓拍一张照片并随请求上传 imageBase64，电脑端与加速度结果交叉核验：
     *   摔倒 + 躺卧       -> 真摔倒，路径 B：急救工单 + L4 事件
     *   摔倒 + 站立/坐姿  -> 疑似误报，留档并派网格员 15 分钟内上门核实
     *   摔倒 + 识别不出人 -> 异常，直派 L3，15 分钟内核实
     *   非摔倒 + 躺卧     -> 正常躺卧（如睡觉），不告警
     * 未携带抓拍照片时回退为仅加速度确认（兼容旧版本与相机权限未授予的情况）。
     */
    private void verifySensor(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        WebUtil.UserBrief u = currentUser(req);
        boolean staff = "ADMIN".equals(u.role) || "GRID".equals(u.role);
        JSONObject b = WebUtil.readJson(req);

        Long elderlyId = b.optLong("elderlyId", 0);
        Elderly elderly;
        if (staff) {
            elderly = elderlyDao.findById(elderlyId);
        } else if ("ELDER".equals(u.role) || "FAMILY".equals(u.role)) {
            List<Long> scope = linkedElderlyIds(u);
            if (elderlyId <= 0 && !scope.isEmpty()) {
                elderlyId = scope.get(0);
            }
            if (!scope.contains(elderlyId)) {
                fail(resp, 403, "未找到与您关联的老人档案，请联系社区网格员");
                return;
            }
            elderly = elderlyDao.findById(elderlyId);
        } else {
            fail(resp, 403, "无权提交跌倒检测");
            return;
        }
        if (elderly == null) {
            fail(resp, 400, "老人档案不存在");
            return;
        }

        boolean motion = b.optBoolean("motionFall", true);
        byte[] image = null;
        String rawImage = b.optString("imageBase64", b.optString("photoBase64", ""));
        if (!rawImage.isEmpty()) {
            try {
                byte[] decoded = decodeImage(rawImage);
                if (decoded != null && decoded.length > 0 && decoded.length <= 6 * 1024 * 1024) {
                    image = decoded;
                }
            } catch (Exception ignored) {
            }
        }

        String photoUrl = "";
        String posture;
        boolean visionMock = false;
        String visionSource;
        String visionError = "";
        double torsoAngle = 0d;
        double hipRatio = 0d;
        String detectReason;
        FallDetector.Verdict verdict = null;
        if (image != null) {
            photoUrl = savePhoto(req, image);
            int[] size = imageSize(image);
            BaiduVisionUtil.Vision vision;
            try {
                vision = BaiduVisionUtil.analyze(image, size[0], size[1], apiKey, secretKey);
            } catch (Exception e) {
                visionError = "百度云调用失败（" + e.getMessage() + "），本次已回退模拟识别";
                try {
                    vision = BaiduVisionUtil.analyze(image, size[0], size[1], "", "");
                } catch (Exception ignored) {
                    fail(resp, 502, "视觉识别失败：" + e.getMessage());
                    return;
                }
            }
            verdict = FallDetector.detect(vision.person, size[0], size[1]);
            posture = verdict.posture;
            visionMock = vision.mock;
            visionSource = vision.source;
            torsoAngle = verdict.angle;
            hipRatio = verdict.hipRatio;
            detectReason = "加速度三步判定" + (motion ? "跌倒" : "未触发")
                    + " + 视觉" + posture + "（" + verdict.reason + "）";
        } else {
            posture = motion ? "未抓拍（传感器确认）" : "未抓拍（无跌倒动作）";
            visionSource = "传感器检测（无抓拍照片）";
            detectReason = motion ? "加速度三步判定跌倒（自由落体→撞击→静止）" : "未检测到跌倒动作";
        }

        boolean hasVision = image != null;
        boolean lying = "躺卧".equals(posture);
        boolean standing = "站立/坐姿".equals(posture);
        String verifyResult;
        String status;
        String message;
        Long ticketId = null;
        Long eventId = null;

        if (hasVision) {
            if (motion && lying) {
                verifyResult = "真摔倒";
                status = "已报警";
                String reason = "AI 双校验：加速度异常 + 视觉确认躺卧（" + verdict.reason + "）";
                ChainOutcome co = startFallChain(elderly, reason,
                        "AI 跌倒检测：失重瞬间抓拍 + 加速度三步判定，视觉确认躺卧，双校验上报");
                ticketId = co.ticketId;
                message = "AI 双校验确认真摔倒：已生成急救工单（id=" + (ticketId == null ? "—" : ticketId)
                        + "）并通知社区管理员与网格员，是否拨打 120 由社区管理员决策。" + co.chainMsg;
            } else if (motion && standing) {
                verifyResult = "疑似误报";
                status = "待核实";
                eventId = dispatchGrid(elderly, "AI 双校验：加速度触发跌倒但视觉显示" + posture
                        + "，疑似误报，请上门核实");
                message = "加速度触发跌倒但失重瞬间抓拍显示" + posture
                        + "，判定为疑似误报，已留档并派网格员 15 分钟内上门核实。";
            } else if (motion) {
                verifyResult = "异常";
                status = "待核实";
                eventId = dispatchGrid(elderly, "AI 双校验：加速度触发跌倒但失重瞬间抓拍未识别到人体，请上门核实");
                message = "加速度触发跌倒但抓拍画面未能识别到人体，已按异常直派网格员 15 分钟内上门核实。";
            } else if (lying) {
                verifyResult = "正常躺卧";
                status = "已排除";
                message = "加速度未触发跌倒，视觉显示躺卧，判定为正常躺卧（如睡觉/休息），不告警。";
            } else {
                verifyResult = "正常";
                status = "已排除";
                message = "未检测到跌倒（加速度正常，照片显示" + posture + "），不告警。";
            }
        } else if (motion) {
            verifyResult = "真摔倒";
            status = "已报警";
            String reason = "AI 跌倒检测：加速度传感器三步判定跌倒（10 秒内未取消，无抓拍照片）";
            ChainOutcome co = startFallChain(elderly, reason,
                    "AI 跌倒检测：加速度传感器三步判定跌倒，锁屏后台守护自动上报");
            ticketId = co.ticketId;
            message = "传感器确认真摔倒：已生成急救工单（id=" + (ticketId == null ? "—" : ticketId)
                    + "）并通知社区管理员与网格员，是否拨打 120 由社区管理员决策。" + co.chainMsg;
        } else {
            verifyResult = "正常";
            status = "已排除";
            message = "未检测到跌倒动作，无需报警。";
        }

        FallEvent f = new FallEvent();
        f.elderlyId = elderly.getId();
        f.motionFall = motion ? 1 : 0;
        f.visionPosture = posture;
        f.visionMock = visionMock ? 1 : 0;
        f.torsoAngle = torsoAngle;
        f.hipRatio = hipRatio;
        f.verifyResult = verifyResult;
        f.status = status;
        f.photoUrl = photoUrl;
        f.ticketId = ticketId;
        f.eventId = eventId;
        f.handled = 0;
        long id = fallDao.add(f);
        f.id = id;
        AlertHub.getInstance().publishFall(f, message, withContext(req, photoUrl));

        JSONObject data = new JSONObject();
        data.put("id", id);
        data.put("elderlyId", elderly.getId());
        data.put("elderlyName", elderly.getName());
        data.put("address", elderly.getAddress() == null ? "" : elderly.getAddress());
        data.put("motionFall", motion);
        data.put("visionPosture", posture);
        data.put("visionMock", visionMock);
        data.put("visionSource", visionSource);
        data.put("visionError", visionError);
        data.put("detectReason", detectReason);
        data.put("torsoAngle", torsoAngle);
        data.put("hipRatio", hipRatio);
        data.put("verifyResult", verifyResult);
        data.put("status", status);
        data.put("ticketId", ticketId == null ? JSONObject.NULL : ticketId);
        data.put("eventId", eventId == null ? JSONObject.NULL : eventId);
        data.put("photoUrl", withContext(req, photoUrl));
        data.put("message", message);
        okData(resp, data);
    }

    private static class ChainOutcome {
        Long ticketId;
        String chainMsg;
    }

    /** 确认真摔倒：生成外呼记录并沿路径 B 启动响应链（生成急救工单 + L4 事件 + 通知管理员/网格员/家属）。 */
    private ChainOutcome startFallChain(Elderly elderly, String reason, String asrText) {
        CallRecord call = new CallRecord();
        call.elderlyId = elderly.getId();
        call.callNo = "FALL" + System.currentTimeMillis();
        call.startTime = new Date();
        call.attempt = 1;
        call.answerType = "跌倒检测";
        call.asrText = asrText;
        call.judgedStatus = "待判定";
        long callId = guardianDao.addCall(call);
        call.id = callId;
        JudgmentEngine.Result jr = new JudgmentEngine.Result(
                JudgmentEngine.LEVEL_EMERGENCY, JudgmentEngine.ST_EMERGENCY, "B", reason);
        ChainOutcome out = new ChainOutcome();
        out.chainMsg = responseEngine.startChain(call, elderly, jr);
        guardianDao.updateJudged(callId, JudgmentEngine.ST_EMERGENCY, JudgmentEngine.LEVEL_EMERGENCY);
        List<EmergencyTicket> tickets = guardianDao.listTickets(elderly.getId(), 1, 1);
        if (!tickets.isEmpty()) {
            out.ticketId = tickets.get(0).getId();
        }
        return out;
    }

    /** 拿不准时派网格员上门：生成 A 链变体（直派三级）响应事件并短信通知，15 分钟内回执。 */
    private Long dispatchGrid(Elderly elderly, String reason) {
        User grid = elderly.getGridId() == null ? null : userDao.findById(elderly.getGridId());
        ResponseEvent ev = new ResponseEvent();
        ev.chainId = ResponsePathEngine.newChainId();
        ev.elderlyId = elderly.getId();
        ev.level = 3;
        ev.path = "A";
        ev.triggerCondition = "跌倒直派三级：" + reason;
        ev.targetType = "网格员";
        ev.targetId = grid == null ? null : grid.getId();
        ev.status = ResponseEvent.ST_NOTIFIED;
        ev.notifyTime = new Date();
        ev.deadline = new Date(System.currentTimeMillis() + 15 * 60 * 1000L);
        long id = guardianDao.addEvent(ev);
        guardianDao.markPendingReceipt(id, ev.deadline);
        if (grid != null && grid.getPhone() != null && grid.getPhone().trim().length() > 0) {
            try {
                SmsGateway.getInstance().send(grid.getPhone().trim(), "上门核实",
                        "【跌倒核实】" + elderly.getName() + "（" + (elderly.getAddress() == null ? "" : elderly.getAddress())
                                + "）AI 检测到疑似跌倒画面，请尽快上门核实并回填结果。");
            } catch (Exception ex) {
                System.err.println("[FallVerify] 网格员短信发送失败：" + ex.getMessage());
            }
        }
        return id;
    }

    /**
     * 高风险但证据不足（视觉躺卧、加速度未触发）：通知社区管理员 10 分钟内核实。
     * 平安守护统一由管理员处理，不依赖家属；管理员超时未回执按 A 链自动升级网格员上门。
     */
    private Long dispatchAdmin(Elderly elderly, String reason) {
        List<User> admins = userDao.list(null, "ADMIN", 1, 20);
        User admin = admins.isEmpty() ? null : admins.get(0);
        ResponseEvent ev = new ResponseEvent();
        ev.chainId = ResponsePathEngine.newChainId();
        ev.elderlyId = elderly.getId();
        ev.level = 1;
        ev.path = "A";
        ev.triggerCondition = "跌倒管理员急核（回执时限 10 分钟）：" + reason;
        ev.targetType = "管理员";
        ev.targetId = admin == null ? null : admin.getId();
        ev.status = ResponseEvent.ST_NOTIFIED;
        ev.notifyTime = new Date();
        ev.deadline = new Date(System.currentTimeMillis() + 10 * 60 * 1000L);
        long id = guardianDao.addEvent(ev);
        guardianDao.markPendingReceipt(id, ev.deadline);
        for (User a : admins) {
            if (a.getPhone() != null && a.getPhone().trim().length() > 0) {
                try {
                    SmsGateway.getInstance().send(a.getPhone().trim(), "跌倒核实",
                            "【跌倒核实】" + elderly.getName() + "（" + (elderly.getAddress() == null ? "" : elderly.getAddress())
                                    + "）照片疑似躺卧，请社区管理员 10 分钟内电话或上门确认；超时将自动升级网格员。");
                } catch (Exception ex) {
                    System.err.println("[FallVerify] 管理员短信发送失败：" + ex.getMessage());
                }
            }
        }
        // 家属仅接收知悉通知，不参与核实或决策
        for (FamilyContact c : elderlyDao.contacts(elderly.getId())) {
            if (c.getPhone() != null && c.getPhone().trim().length() > 0) {
                try {
                    SmsGateway.getInstance().send(c.getPhone().trim(), "守护通知",
                            "【守护通知】" + elderly.getName() + " 跌倒检测发现异常，已通知社区管理员核实处理，请保持电话畅通。您只需知悉，无需进行核实或决策。");
                } catch (Exception ex) {
                    System.err.println("[FallVerify] 家属通知发送失败：" + ex.getMessage());
                }
            }
        }
        return id;
    }

    // ==================== 轮询查询 ====================

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireLogin(req, resp)) {
            return;
        }
        WebUtil.UserBrief u = currentUser(req);
        boolean staff = "ADMIN".equals(u.role) || "GRID".equals(u.role);
        long sinceId = WebUtil.paramLong(req, "sinceId", 0);
        boolean onlyNew = "1".equals(WebUtil.param(req, "onlyNew", "0"));
        long elderlyId = WebUtil.paramLong(req, "elderlyId", 0);
        String status = WebUtil.param(req, "status", "");
        Integer days = daysParam(req);
        int pageNum = pageParam(req);
        int pageSize = pageSizeParam(req, 20);

        List<Long> scope = null;
        if (!staff) {
            if (!"ELDER".equals(u.role) && !"FAMILY".equals(u.role)) {
                fail(resp, 403, "无权查看跌倒事件");
                return;
            }
            scope = linkedElderlyIds(u);
            if (scope.isEmpty()) {
                okData(resp, new JSONArray());
                return;
            }
            if (elderlyId > 0) {
                if (!scope.contains(elderlyId)) {
                    fail(resp, 403, "无权查看该老人的跌倒事件");
                    return;
                }
                scope = new ArrayList<Long>();
                scope.add(elderlyId);
            }
        } else if (elderlyId > 0) {
            scope = new ArrayList<Long>();
            scope.add(elderlyId);
        }
        boolean paged = isPaged(req) && staff;

        List<FallEvent> list = fallDao.list(scope, sinceId > 0 ? sinceId : null, onlyNew,
                status.isEmpty() ? null : status, days,
                paged ? pageNum : 1, paged ? pageSize : 100);
        JSONArray arr = JsonUtil.fromList(list);
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            Elderly e = elderlyDao.findById(o.optLong("elderlyId", 0));
            o.put("elderlyName", e == null ? "" : e.getName());
            o.put("address", e == null ? "" : (e.getAddress() == null ? "" : e.getAddress()));
            o.put("phone", e == null ? "" : (e.getPhone() == null ? "" : e.getPhone()));
            o.put("photoUrl", withContext(req, o.optString("photoUrl", "")));
        }
        if (paged) {
            long total = fallDao.count(scope, sinceId > 0 ? sinceId : null, onlyNew,
                    status.isEmpty() ? null : status, days);
            okData(resp, pagedData(arr, total, pageNum, pageSize));
        } else {
            okData(resp, arr);
        }
    }

    // ==================== 辅助 ====================

    /** 给站内相对路径补上应用上下文前缀，兼容 /WarmVillage、/red 及根路径部署。 */
    private String withContext(HttpServletRequest req, String path) {
        if (path == null || path.trim().isEmpty()) {
            return "";
        }
        if (path.startsWith("http://") || path.startsWith("https://")) {
            return path;
        }
        String ctx = req.getContextPath();
        return (ctx == null ? "" : ctx) + path;
    }

    private List<Long> linkedElderlyIds(WebUtil.UserBrief u) {
        List<Long> ids = new ArrayList<Long>();
        String phone = u.phone == null ? "" : u.phone;
        for (Elderly e : elderlyDao.list(phone, null, 1, 100)) {
            ids.add(e.getId());
        }
        return ids;
    }

    private byte[] decodeImage(String raw) {
        String s = raw == null ? "" : raw.trim();
        int comma = s.indexOf("base64,");
        if (comma >= 0) {
            s = s.substring(comma + 7);
        }
        s = s.replaceAll("\\s", "");
        if (s.isEmpty()) {
            return null;
        }
        return Base64.getDecoder().decode(s);
    }

    private int[] imageSize(byte[] bytes) {
        try {
            BufferedImage img = ImageIO.read(new ByteArrayInputStream(bytes));
            if (img != null && img.getWidth() > 0 && img.getHeight() > 0) {
                return new int[]{img.getWidth(), img.getHeight()};
            }
        } catch (Exception ignored) {
        }
        return new int[]{640, 480};
    }

    private String savePhoto(HttpServletRequest req, byte[] bytes) {
        try {
            String dir = req.getServletContext().getRealPath("/uploads/fall");
            File d = new File(dir);
            if (!d.exists()) {
                d.mkdirs();
            }
            String name = UUID.randomUUID().toString().replace("-", "") + ".jpg";
            FileOutputStream fos = new FileOutputStream(new File(d, name));
            try {
                fos.write(bytes);
            } finally {
                fos.close();
            }
            return "/uploads/fall/" + name;
        } catch (Exception e) {
            System.err.println("[FallVerify] 照片保存失败：" + e.getMessage());
            return "";
        }
    }
}
