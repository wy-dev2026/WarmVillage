package com.community.engine;

import com.community.dao.ElderlyDao;
import com.community.dao.GuardianDao;
import com.community.dao.UserDao;
import com.community.entity.*;
import com.community.gateway.AlertHub;
import com.community.gateway.SmsGateway;
import com.community.util.DbUtil;

import java.util.Date;
import java.util.List;
import java.util.UUID;

/**
 * 分级响应引擎（独立领域服务）：两条响应路径 + 事件闭环状态机。
 * 平安守护统一由社区管理员核实与决策，不依赖家属操作；家属仅可只读查看状态。
 *
 * 路径 A 异常核实链：一般不适/答非所问/未接
 *   一级管理员核实(30min) -> 二级管理员跟进(30min) -> 三级网格员上门(60min, 最终兜底)
 *   三级兜底终止规则：L3 是最终一级，上门后无论是否找到老人，超时或回执都关闭事件并写明处理结果，
 *   不再生成下一级，避免事件链无限挂起。
 * 路径 B 紧急直触链：按键2 / 高危词
 *   直接生成急救工单，转播社区管理员与网格员；由管理员核实并决策是否送医，系统不自动拨打120。
 * 误报撤销三层收口：家属/网格员现场核实提交撤销申请 -> 管理员复核执行撤销 -> 留痕不删记录
 * （申请与复核字段均保留，记录只变更状态，不物理删除）。
 */
public class ResponsePathEngine {

    /** 各级回执超时时间（分钟）。 */
    public static final int TIMEOUT_LEVEL1 = 30;
    public static final int TIMEOUT_LEVEL2 = 30;
    public static final int TIMEOUT_LEVEL3 = 60;

    /** ③ 核实时限：转播后多久没回填核实结果就升级通知社区负责人。 */
    public static final int VERIFY_TIMEOUT_MIN = 10;
    /** ④ 决策时限：核实超时后多久仍未决策，再升级催办。 */
    public static final int DECISION_TIMEOUT_MIN = 15;

    /** ④ 决策只允许二选一。 */
    public static final String DECISION_HOSPITAL = "已送医";
    public static final String DECISION_NONE = "无需送医";

    private final GuardianDao guardianDao = new GuardianDao();
    private final ElderlyDao elderlyDao = new ElderlyDao();
    private final com.community.dao.FallEventDao fallDao = new com.community.dao.FallEventDao();
    private final UserDao userDao = new UserDao();
    private final com.community.dao.LogDao logDao = new com.community.dao.LogDao();
    private final SmsGateway sms = SmsGateway.getInstance();

    public static String newChainId() {
        return "C" + System.currentTimeMillis() + UUID.randomUUID().toString().replace("-", "").substring(0, 6);
    }

    // ==================== 判定后的链路启动 ====================

    /**
     * 依据判定结果启动响应链路。
     *
     * @return 处理说明，便于界面展示与日志
     */
    public String startChain(CallRecord call, Elderly elderly, JudgmentEngine.Result judge) {
        return DbUtil.inTransaction(conn -> doStartChain(call, elderly, judge));
    }

    private String doStartChain(CallRecord call, Elderly elderly, JudgmentEngine.Result judge) {
        if (elderly == null) {
            return "老人档案不存在";
        }
        if (judge.level == JudgmentEngine.LEVEL_NORMAL) {
            return "判定正常，无需响应";
        }
        if (judge.path == null) {
            judge.path = "A";
        }
        String chainId = newChainId();
        if (JudgmentEngine.LEVEL_EMERGENCY == judge.level) {
            return startEmergency(call, elderly, judge, chainId);
        }
        int level = judge.level == JudgmentEngine.LEVEL_NO_RESPONSE ? 2 : 1;
        int minutes = level == 2 ? TIMEOUT_LEVEL2 : TIMEOUT_LEVEL1;
        User admin = firstAdmin();
        ResponseEvent ev = new ResponseEvent();
        ev.chainId = chainId;
        ev.parentEventId = null;
        ev.callRecordId = call.getId();
        ev.elderlyId = elderly.getId();
        ev.level = level;
        ev.path = "A";
        ev.triggerCondition = judge.status + "：" + judge.reason;
        ev.targetType = "管理员";
        ev.targetId = admin == null ? null : admin.getId();
        ev.status = ResponseEvent.ST_PENDING_NOTIFY;
        ev.notifyTime = new Date();
        ev.deadline = plusMinutes(ev.notifyTime, minutes);
        long id = guardianDao.addEvent(ev);
        String who = admin == null ? "社区管理员" : (admin.getRealName() + " " + admin.getPhone());
        String sourceLabel = "外呼";
        if (call != null && call.callNo != null) {
            if (call.callNo.startsWith("SAFE-")) {
                sourceLabel = "语音报平安";
            } else if (call.callNo.startsWith("HELP-")) {
                sourceLabel = "一键求助";
            } else if (call.callNo.startsWith("FALL")) {
                sourceLabel = "跌倒检测";
            }
        }
        notify(admin == null ? null : admin.getPhone(), "告警",
                "【社区平安守护】" + elderly.getName() + "（" + elderly.getAddress() + "）" + sourceLabel
                        + "判定为“" + judge.status + "”，级别 " + level + "。请社区管理员尽快核实并回执确认安全。");
        // 通知后进入“待回执”，超时由定时任务升级
        guardianDao.markPendingReceipt(id, ev.getDeadline());
        // 仅向家属发送知悉通知，不生成待家属处理的事件，也不需要家属做任何决策
        notifyFamilyNotice(elderly.getId(), "【平安守护通知】" + elderly.getName() + " " + sourceLabel
                + "判定为“" + judge.status + "”，已转社区管理员核实处理，请保持电话畅通。您只需知悉，无需进行核实或决策。");
        return "已生成" + (level == 1 ? "一级关注" : "二级无回应") + "事件（id=" + id + "），通知对象：" + who
                + "，" + minutes + " 分钟内未回执将升级";
    }

    /** 路径 B：紧急直触链。 */
    private String startEmergency(CallRecord call, Elderly elderly, JudgmentEngine.Result judge, String chainId) {
        EmergencyTicket ticket = new EmergencyTicket();
        ticket.elderlyId = elderly.getId();
        ticket.callRecordId = call.getId();
        ticket.triggerDesc = judge.reason;
        ticket.decision = "未决策";
        ticket.status = "未闭环";
        ticket.notifyGridTime = new Date();
        // ② 转播时启动计时：超时未核实则升级通知社区负责人
        ticket.deadline = plusMinutes(ticket.notifyGridTime, VERIFY_TIMEOUT_MIN);
        long ticketId = guardianDao.addTicket(ticket);
        // 所有紧急信号统一经此路径生成急救工单：立即向在线管理员/网格员推送实时告警
        AlertHub.getInstance().publishEmergency(elderly, judge.reason, ticketId);

        ResponseEvent ev = new ResponseEvent();
        ev.chainId = chainId;
        ev.parentEventId = null;
        ev.callRecordId = call.getId();
        ev.elderlyId = elderly.getId();
        ev.level = 4;
        ev.path = "B";
        ev.triggerCondition = judge.status + "：" + judge.reason;
        ev.targetType = "急救工单";
        ev.targetId = ticketId;
        ev.status = ResponseEvent.ST_NOTIFIED;
        ev.notifyTime = new Date();
        ev.deadline = null; // 人工兜底，不设自动升级
        guardianDao.addEvent(ev);

        String content = "【紧急告警】" + elderly.getName() + "（" + elderly.getAddress() + "）触发紧急信号："
                + judge.reason + "。系统已生成急救工单，请社区管理员立即核实并决定是否拨打 120；平台不会自动拨打。";
        for (User admin : userDao.list(null, "ADMIN", 1, 20)) {
            notify(admin.getPhone(), "紧急告警", content);
        }
        User grid = elderly.getGridId() == null ? null : userDao.findById(elderly.getGridId());
        notify(grid == null ? null : grid.getPhone(), "紧急知情", content);
        // 仅向家属发送知悉通知，由社区管理员统一核实决策
        notifyFamilyNotice(elderly.getId(), "【紧急守护通知】" + elderly.getName() + "（" + elderly.getAddress()
                + "）触发紧急信号，社区管理员已收到通知并统一核实、决定是否拨打 120，请保持电话畅通。您只需知悉，无需进行核实或决策。");
        return "已生成急救工单（id=" + ticketId + "）并通知社区管理员与网格员，等待管理员核实决策";
    }

    /**
     * 双信号交叉验证事件：当日吃药提醒未确认 且 当日外呼异常 同时成立时生成 A 链一级事件。
     * 单独的“吃药未确认”不生成事件，避免老人只是没点确认就误报。
     */
    public String startCrossCheckEvent(Elderly elderly, String detail) {
        return DbUtil.inTransaction(conn -> doStartCrossCheckEvent(elderly, detail));
    }

    private String doStartCrossCheckEvent(Elderly elderly, String detail) {
        User admin = firstAdmin();
        ResponseEvent ev = new ResponseEvent();
        ev.chainId = newChainId();
        ev.parentEventId = null;
        ev.callRecordId = null;
        ev.elderlyId = elderly.getId();
        ev.level = 1;
        ev.path = "A";
        ev.triggerCondition = "【双信号】吃药未确认+外呼异常：" + detail;
        ev.targetType = "管理员";
        ev.targetId = admin == null ? null : admin.getId();
        ev.status = ResponseEvent.ST_PENDING_NOTIFY;
        ev.notifyTime = new Date();
        ev.deadline = plusMinutes(ev.notifyTime, TIMEOUT_LEVEL1);
        long id = guardianDao.addEvent(ev);
        String who = admin == null ? "社区管理员" : (admin.getRealName() + " " + admin.getPhone());
        notify(admin == null ? null : admin.getPhone(), "告警",
                "【社区平安守护·双信号】" + elderly.getName() + "（" + elderly.getAddress()
                        + "）今日吃药提醒未确认且外呼异常，请尽快核实并回执确认安全。");
        guardianDao.markPendingReceipt(id, ev.getDeadline());
        notifyFamilyNotice(elderly.getId(), "【平安守护通知】" + elderly.getName()
                + " 今日吃药提醒未确认且外呼异常，已通知社区管理员核实处理，请保持电话畅通。您只需知悉，无需进行核实或决策。");
        return "已生成双信号交叉验证事件（id=" + id + "），通知对象：" + who + "，" + TIMEOUT_LEVEL1 + " 分钟内未回执将升级";
    }

    // ==================== 超时升级 ====================

    /** 定时扫描：把超过回执期限的事件升级到下一级。 */
    public int upgradeSweep() {
        List<ResponseEvent> list = guardianDao.listTimeoutPending(new Date());
        int count = 0;
        for (ResponseEvent e : list) {
            try {
                if (upgradeOne(e)) {
                    count++;
                }
            } catch (Exception ex) {
                System.err.println("[ResponsePathEngine] 升级失败 event=" + e.getId() + " " + ex.getMessage());
            }
        }
        return count;
    }

    /** 手动触发升级（演示/管理端用）。 */
    public String manualUpgrade(Long eventId) {
        ResponseEvent e = guardianDao.findEvent(eventId);
        if (e == null) {
            return "事件不存在";
        }
        if (!ResponseEvent.ST_PENDING_RECEIPT.equals(e.getStatus())) {
            return "事件当前状态为「" + e.getStatus() + "」，不可升级";
        }
        if (e.getLevel() != null && e.getLevel() >= 3) {
            return upgradeOne(e)
                    ? "三级上门已是最终兜底：已关闭事件并写明处理结果，不再升级"
                    : "操作未生效（可能已被并发处理）";
        }
        boolean ok = upgradeOne(e);
        return ok ? "事件 " + eventId + " 已升级，旧事件置为「已升级」并生成子事件"
                : "升级未生效（可能已被并发处理）";
    }

    private boolean upgradeOne(ResponseEvent e) {
        return DbUtil.inTransaction(conn -> doUpgradeOne(e));
    }

    private boolean doUpgradeOne(ResponseEvent e) {
        if (!"A".equals(e.getPath())) {
            // 路径 B 不设自动升级，交人工兜底
            guardianDao.update("UPDATE response_event SET status=? WHERE id=? AND status=?",
                    ResponseEvent.ST_EXPIRED, e.getId(), ResponseEvent.ST_PENDING_RECEIPT);
            return false;
        }
        if (e.getLevel() == null) {
            return false;
        }
        if (e.getLevel() >= 3) {
            // 三级上门是最终兜底：超时也按终止处理，关闭事件并写明处理结果，不再升级，避免链无限挂起
            Date now = new Date();
            String resultText = "三级上门兜底终止：超时未回填，系统按最终兜底关闭（无论是否找到老人均终止，不再升级）";
            int rows = guardianDao.update("UPDATE response_event SET status=?,handle_result=?,closed_at=?,version=version+1 "
                            + "WHERE id=? AND status=?",
                    ResponseEvent.ST_CLOSED, resultText, now, e.getId(), ResponseEvent.ST_PENDING_RECEIPT);
            if (rows > 0) {
                Elderly el = elderlyDao.findById(e.getElderlyId());
                String who = el == null ? String.valueOf(e.getElderlyId()) : el.getName();
                logDao.audit(null, "GUARDIAN_L3_FALLBACK",
                        "三级上门为最终兜底，超时自动终止关闭并写明处理结果：" + who, "-");
                User grid = el == null || el.getGridId() == null ? null : userDao.findById(el.getGridId());
                notify(grid == null ? null : grid.getPhone(), "上门兜底",
                        "【上门兜底终止】" + who + " 的三级上门任务已按最终兜底关闭，不再升级；"
                                + "请补充现场处理结果，如老人异常请直接联系社区管理员。");
            }
            return rows > 0;
        }

        // 抢升级权：仅当仍是“待回执”才升级，避免与管理员回执并发导致重复升级
        int grabbed = guardianDao.markUpgradedIfPendingReceipt(e.getId());
        if (grabbed == 0) {
            return false;
        }
        // 跌倒急核变体：管理员 10 分钟未回执时不再走二级，直接升级网格员上门（15 分钟）
        boolean fallFast = e.getLevel() == 1 && e.getTriggerCondition() != null
                && (e.getTriggerCondition().startsWith("跌倒管理员急核")
                    || e.getTriggerCondition().startsWith("跌倒家属急核"));
        int nextLevel = fallFast ? 3 : e.getLevel() + 1;
        int minutes = fallFast ? 15 : (nextLevel == 3 ? TIMEOUT_LEVEL3 : TIMEOUT_LEVEL2);
        Elderly elderly = elderlyDao.findById(e.getElderlyId());
        ResponseEvent child = new ResponseEvent();
        child.chainId = e.getChainId();
        child.parentEventId = e.getId();
        child.callRecordId = e.getCallRecordId();
        child.elderlyId = e.getElderlyId();
        child.level = nextLevel;
        child.path = "A";
        child.triggerCondition = fallFast
                ? "跌倒急核超时：管理员 10 分钟未回执，直派网格员上门（回执 15 分钟）"
                : "上一级超时未回执，自动升级";
        child.status = ResponseEvent.ST_NOTIFIED;
        child.notifyTime = new Date();
        child.deadline = plusMinutes(child.notifyTime, minutes);

        String targetName;
        if (nextLevel == 3) {
            child.targetType = "网格员";
            User grid = elderly == null || elderly.getGridId() == null ? null : userDao.findById(elderly.getGridId());
            child.targetId = grid == null ? null : grid.getId();
            targetName = grid == null ? "未配置网格员" : grid.getRealName();
            notify(grid == null ? null : grid.getPhone(), "上门派单",
                    fallFast
                            ? "【上门派单·跌倒】" + name(elderly) + "（" + address(elderly) + "）管理员 10 分钟未回执，"
                                    + "请立即上门核实（15 分钟内回填），必要时联系社区管理员决定是否送医。"
                            : "【上门派单】" + name(elderly) + "（" + address(elderly) + "）平安守护三级响应，"
                                    + "管理员未回执，请尽快上门查看并回填结果。");
        } else {
            User admin = firstAdmin();
            child.targetType = "管理员";
            child.targetId = admin == null ? null : admin.getId();
            targetName = admin == null ? "社区管理员" : admin.getRealName();
            notify(admin == null ? null : admin.getPhone(), "升级告警",
                    "【升级告警】" + name(elderly) + " 的平安守护事件已升级为二级，请社区管理员立即联系老人并回执确认。");
        }
        long childId = guardianDao.addEvent(child);
        guardianDao.markPendingReceipt(childId, child.getDeadline());
        System.out.println("[ResponsePathEngine] 事件 " + e.getId() + "(L" + e.getLevel() + ") -> "
                + childId + "(L" + nextLevel + ")，通知 " + targetName);
        return true;
    }

    // ==================== 回执确认 ====================

    /**
     * 回执确认：乐观锁保证幂等，确认后同 chain_id 下所有未关闭事件级联关闭。
     *
     * @return true=确认成功；false=事件不存在或已被并发处理
     */
    public boolean confirm(Long eventId, Long userId, String resultText) {
        return DbUtil.inTransaction(conn -> doConfirm(eventId, userId, resultText));
    }

    private boolean doConfirm(Long eventId, Long userId, String resultText) {
        ResponseEvent e = guardianDao.findEvent(eventId);
        if (e == null) {
            return false;
        }
        int version = e.getVersion() == null ? 0 : e.getVersion();
        int rows = guardianDao.confirmWithLock(eventId, userId, resultText, version);
        if (rows > 0) {
            int closed = guardianDao.cascadeClose(e.getChainId(), new Date());
            System.out.println("[ResponsePathEngine] 事件 " + eventId + " 回执确认，级联关闭 " + closed + " 个事件");
            return true;
        }
        return false;
    }

    /** 急救工单人工决策（是否拨打 120）。系统只记录决策，不自动呼叫。 */
    /** ③ 核实：由社区管理员统一回填核实结果，不依赖家属；只写核实字段，不直接闭环。 */
    public boolean verifyEmergency(Long ticketId, String result) {
        return DbUtil.inTransaction(conn -> doVerifyEmergency(ticketId, result));
    }

    private boolean doVerifyEmergency(Long ticketId, String result) {
        EmergencyTicket t = guardianDao.findTicket(ticketId);
        if (t == null || !"未闭环".equals(t.getStatus())) {
            return false;
        }
        String text = result == null ? "" : result.trim();
        if (text.isEmpty()) {
            return false;
        }
        if (text.length() > 190) {
            text = text.substring(0, 190);
        }
        Date now = new Date();
        guardianDao.updateGridVerify(ticketId, text, now);
        logDao.audit(null, "EMERGENCY_VERIFY",
                "工单 " + ticketId + " 管理员核实回填：" + text, "-");
        return true;
    }

    /** ④ 决策：必须二选一（已送医 / 无需送医），并记录决策人、时间、方式。 */
    public boolean decideEmergency(Long ticketId, String decision, String by, String method) {
        return decideEmergency(ticketId, decision, by, method, false);
    }

    /**
     * ④ 决策：统一由社区管理员在回填核实结果后决策；substitute 仅保留兼容，不再要求家属确认。
     */
    public boolean decideEmergency(Long ticketId, String decision, String by, String method, boolean substitute) {
        return DbUtil.inTransaction(conn -> doDecideEmergency(ticketId, decision, by, method, substitute));
    }

    private boolean doDecideEmergency(Long ticketId, String decision, String by, String method, boolean substitute) {
        EmergencyTicket t = guardianDao.findTicket(ticketId);
        if (t == null || !"未闭环".equals(t.getStatus())) {
            return false;
        }
        String d = normalizeDecision(decision);
        if (d == null) {
            return false;
        }
        if (isBlank(t.getGridVerify())) {
            // 决策前提：管理员已回填核实结果
            return false;
        }
        String m = method == null || method.trim().isEmpty() ? "现场" : method.trim();
        int rows = guardianDao.updateDecision(ticketId, d, "已闭环", new Date(), by, m);
        if (rows > 0) {
            // 工单闭环后同步关闭它对应的 L4 告警事件，保证事件与工单状态一致
            guardianDao.closeLinkedEvents(ticketId, "随工单闭环：" + d, new Date());
            // 由跌倒触发的工单，同时把跌倒记录收口，避免管理端一直显示「标记已处理」
            fallDao.markHandledByTicket(ticketId, "随工单闭环：" + d);
            AlertHub.getInstance().broadcastSummary();
        }
        logDao.audit(null, "EMERGENCY_DECISION",
                "工单 " + ticketId + " 决策：" + d + "（决策人 " + by + "，" + m + "）", "-");
        return true;
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }

    /** 决策项只认两个值，兼容旧文案。 */
    public static String normalizeDecision(String decision) {        if (decision == null) {
            return null;
        }
        String d = decision.trim();
        if (DECISION_HOSPITAL.equals(d) || "已拨打120".equals(d)) {
            return DECISION_HOSPITAL;
        }
        if (DECISION_NONE.equals(d) || "无需急救".equals(d)) {
            return DECISION_NONE;
        }
        return null;
    }

    /**
     * ⑤ 误报撤销第一层（现场核实）：家属或网格员现场确认是误报后提交撤销申请。
     * 此时工单仍为“未闭环”，不自动消警，必须等管理员复核确认后才真正撤销。
     */
    public boolean requestRevoke(Long ticketId, String reason, String by) {
        return DbUtil.inTransaction(conn -> doRequestRevoke(ticketId, reason, by));
    }

    private boolean doRequestRevoke(Long ticketId, String reason, String by) {
        EmergencyTicket t = guardianDao.findTicket(ticketId);
        if (t == null || !"未闭环".equals(t.getStatus())) {
            return false;
        }
        String r = reason == null ? "" : reason.trim();
        if (r.isEmpty()) {
            return false;
        }
        if (r.length() > 190) {
            r = r.substring(0, 190);
        }
        int rows = guardianDao.requestRevoke(ticketId, r, by, new Date());
        if (rows > 0) {
            logDao.audit(null, "EMERGENCY_REVOKE_REQUEST",
                    "工单 " + ticketId + " 现场核实申请撤销：" + r + "（" + by + "）", "-");
            for (User admin : userDao.list(null, "ADMIN", 1, 20)) {
                notify(admin.getPhone(), "撤销待复核",
                        "【误报撤销待复核】急救工单 #" + ticketId + " 已由" + by
                                + "现场核实申请撤销：" + r + "，请管理员复核确认后才生效。");
            }
        }
        return rows > 0;
    }

    /**
     * ⑤ 误报撤销第二/三层（管理员复核 + 留痕）：管理员复核通过后才把工单置为“已撤销”，
     * 同时关闭关联事件，但申请记录、撤销原因、操作人、时间全部保留，记录不物理删除。
     */
    public boolean revokeEmergency(Long ticketId, String reason, String by) {
        return DbUtil.inTransaction(conn -> doRevokeEmergency(ticketId, reason, by));
    }

    private boolean doRevokeEmergency(Long ticketId, String reason, String by) {
        EmergencyTicket t = guardianDao.findTicket(ticketId);
        if (t == null) {
            return false;
        }
        String r = reason == null ? "" : reason.trim();
        if (r.isEmpty()) {
            return false;
        }
        if ("已撤销".equals(t.getStatus())) {
            return false;
        }
        guardianDao.revoke(ticketId, r.length() > 190 ? r.substring(0, 190) : r, by, new Date());
        // 误报撤销同样要收回对应的告警事件，否则页面会一直挂着待处理
        guardianDao.closeLinkedEvents(ticketId, "误报已撤销（管理员复核）：" + r, new Date());
        fallDao.markHandledByTicket(ticketId, "误报已撤销：" + r);
        AlertHub.getInstance().broadcastSummary();
        String requestInfo = isBlank(t.getRevokeRequestBy()) ? ""
                : "；现场申请：" + t.getRevokeRequestBy() + "：" + t.getRevokeRequestReason();
        logDao.audit(null, "EMERGENCY_REVOKE",
                "工单 " + ticketId + " 管理员复核撤销：" + r + "（" + by + "）" + requestInfo, "-");
        return true;
    }

    /**
     * 超时自动升级：
     * 一级——核实超时，升级通知社区负责人；
     * 二级——决策仍超时，再升级催办。
     */
    public int escalateEmergencySweep() {
        return DbUtil.inTransaction(conn -> doEscalateEmergencySweep());
    }

    private int doEscalateEmergencySweep() {
        int count = 0;
        for (EmergencyTicket t : guardianDao.listEscalatable()) {
            int level = t.escalateLevel == null ? 0 : t.escalateLevel;
            if (level == 0) {
                guardianDao.updateEscalation(t.id, 1,
                        "核实超时：管理员未在 " + VERIFY_TIMEOUT_MIN + " 分钟内回填核实结果");
                notifyCommunityLeader(t, "核实超时", "请社区管理员立即联系老人并回填核实结果");
                count++;
            } else if (level == 1 && t.deadline != null
                    && System.currentTimeMillis() - t.deadline.getTime() >= DECISION_TIMEOUT_MIN * 60_000L) {
                guardianDao.updateEscalation(t.id, 2, "决策超时：已自动升级催办");
                notifyCommunityLeader(t, "决策超时", "请立即现场核实并完成送医决策");
                count++;
            }
        }
        if (count > 0) {
            logDao.audit(null, "EMERGENCY_ESCALATE", "本轮自动升级工单 " + count + " 条", "-");
        }
        return count;
    }

    /** 升级通知社区负责人（管理员），同时抄送该老人的网格员。 */
    private void notifyCommunityLeader(EmergencyTicket t, String scene, String action) {
        Elderly elderly = elderlyDao.findById(t.elderlyId);
        String content = "【急救工单升级】" + scene + "｜" + name(elderly) + "（" + address(elderly)
                + "）工单 #" + t.id + "。" + action + "。系统未自动拨打 120。";
        for (User admin : userDao.list(null, "ADMIN", 1, 20)) {
            notify(admin.getPhone(), scene, content);
        }
        if (elderly != null && elderly.getGridId() != null) {
            User grid = userDao.findById(elderly.getGridId());
            notify(grid == null ? null : grid.getPhone(), scene, content);
        }
    }

    // ==================== 辅助 ====================

    private User firstAdmin() {
        List<User> admins = userDao.list(null, "ADMIN", 1, 20);
        return admins.isEmpty() ? null : admins.get(0);
    }

    /** 家属只接收知悉通知，不参与核实、回执或送医决策。 */
    private void notifyFamilyNotice(Long elderlyId, String content) {
        for (FamilyContact c : elderlyDao.contacts(elderlyId)) {
            if (c.getPhone() == null || c.getPhone().trim().isEmpty()) {
                continue;
            }
            try {
                SmsGateway.getInstance().send(c.getPhone().trim(), "守护通知", content);
            } catch (Exception ex) {
                System.err.println("[ResponsePathEngine] 家属通知发送失败：" + ex.getMessage());
            }
        }
    }

    private String name(Elderly e) {
        return e == null ? "未知老人" : e.getName();
    }

    private String address(Elderly e) {
        return e == null ? "" : (e.getAddress() == null ? "" : e.getAddress());
    }

    private Date plusMinutes(Date base, int minutes) {
        return new Date(base.getTime() + minutes * 60_000L);
    }

    private void notify(String phone, String scene, String content) {
        if (phone == null || phone.trim().isEmpty()) {
            return;
        }
        try {
            sms.send(phone.trim(), scene, content);
        } catch (Exception ex) {
            System.err.println("[ResponsePathEngine] 短信发送失败：" + ex.getMessage());
        }
    }
}
