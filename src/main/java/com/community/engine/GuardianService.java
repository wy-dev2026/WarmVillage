package com.community.engine;

import com.community.dao.ElderlyDao;
import com.community.dao.GuardianDao;
import com.community.dao.ReminderDao;
import com.community.entity.CallRecord;
import com.community.entity.Elderly;
import com.community.gateway.CallGateway;
import com.community.util.DbUtil;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * 平安守护调度服务：外呼触发（分批错峰）+ 结果回写 + 判定路由。
 * 真实外呼平台只需替换 {@link CallGateway} 实现；重拨、频率限制、失败队列在此显式表达。
 */
public class GuardianService {

    private final ElderlyDao elderlyDao = new ElderlyDao();
    private final GuardianDao guardianDao = new GuardianDao();
    private final ReminderDao reminderDao = new ReminderDao();
    private final CallGateway callGateway = CallGateway.getInstance();
    private final JudgmentEngine judgmentEngine = new JudgmentEngine();
    private final ResponsePathEngine responsePathEngine = new ResponsePathEngine();

    /** 单批最大外呼数（错峰分批，避免瞬时并发压垮线路）。 */
    public static final int BATCH_SIZE = 20;
    /** 两次外呼之间的最小间隔毫秒（频率限制）。 */
    public static final long CALL_INTERVAL_MS = 200L;
    /** 最大重拨次数。 */
    public static final int MAX_ATTEMPT = 3;

    public static class BatchResult {
        public int total;
        public int submitted;
        /** 当天已主动报平安、免打扰跳过的人数与姓名。 */
        public int skipped;
        public List<String> skippedNames = new ArrayList<String>();
        public List<String> errors = new ArrayList<String>();

        public String summary() {
            return "应呼 " + total + " 人，成功提交 " + submitted + " 路，免打扰跳过 " + skipped
                    + " 人，失败 " + errors.size() + " 路";
        }
    }

    /**
     * 批量外呼：对给定老人（或全部启用老人）生成外呼记录并调用外呼适配器。
     *
     * @param elderlyIds 指定老人；为空表示全部启用老人
     */
    public BatchResult dispatch(List<Long> elderlyIds) {
        List<Elderly> list;
        if (elderlyIds == null || elderlyIds.isEmpty()) {
            list = elderlyDao.listAllActive();
        } else {
            list = new ArrayList<Elderly>();
            for (Long id : elderlyIds) {
                Elderly e = elderlyDao.findById(id);
                if (e != null && Integer.valueOf(1).equals(e.getStatus())) {
                    list.add(e);
                }
            }
        }
        BatchResult r = new BatchResult();
        r.total = list.size();
        int seq = 0;
        // 免打扰校验窗口：当天 00:00 至次日 00:00，当天已主动报平安的老人不再外呼
        java.util.Calendar cal = java.util.Calendar.getInstance();
        cal.set(java.util.Calendar.HOUR_OF_DAY, 0);
        cal.set(java.util.Calendar.MINUTE, 0);
        cal.set(java.util.Calendar.SECOND, 0);
        cal.set(java.util.Calendar.MILLISECOND, 0);
        java.util.Date dayStart = cal.getTime();
        cal.add(java.util.Calendar.DAY_OF_MONTH, 1);
        java.util.Date dayEnd = cal.getTime();
        for (Elderly e : list) {
            if (guardianDao.hasReportedSafe(e.getId(), dayStart, dayEnd)) {
                r.skipped++;
                r.skippedNames.add(e.getName());
                System.out.println("[GuardianService] 免打扰跳过 " + e.getName() + "（id=" + e.getId()
                        + "）：今日已主动报平安");
                continue;
            }
            if (seq >= BATCH_SIZE) {
                r.errors.add("超出单批上限 " + BATCH_SIZE + "，其余请分批触发");
                break;
            }
            try {
                CallRecord c = new CallRecord();
                c.elderlyId = e.getId();
                c.callNo = "CALL" + System.currentTimeMillis() + String.format("%03d", seq);
                c.startTime = new Date();
                c.attempt = 1;
                c.judgedStatus = "待判定";
                c.responseLevel = null;
                long callId = guardianDao.addCall(c);
                CallGateway.Outcome out = callGateway.placeCall(e.getId(), c.getCallNo(), 1);
                if (out.accepted) {
                    r.submitted++;
                } else {
                    r.errors.add(e.getName() + "：" + out.message);
                }
                seq++;
                Thread.sleep(CALL_INTERVAL_MS);
            } catch (Exception ex) {
                // 失败队列：记录错误，后续可由定时任务重试
                r.errors.add(e.getName() + "：" + ex.getMessage());
            }
        }
        return r;
    }

    /** 创建一路外呼记录（供手动触发）。 */
    public Long createCall(Long elderlyId, int attempt) {
        CallRecord c = new CallRecord();
        c.elderlyId = elderlyId;
        c.callNo = "CALL" + System.currentTimeMillis() + "_" + attempt;
        c.startTime = new Date();
        c.attempt = attempt;
        c.judgedStatus = "待判定";
        long callId = guardianDao.addCall(c);
        callGateway.placeCall(elderlyId, c.getCallNo(), attempt);
        return callId;
    }

    /**
     * 回写外呼结果并执行两级判定与分级响应。
     * 演示环境下由“模拟外呼”界面调用，可完整走通状态机。
     *
     * @param answerType 语音 / 按键 / 未接
     * @param dtmfKey    按键值
     * @param asrText    语音转写
     */
    public String handleOutcome(Long callId, String answerType, String dtmfKey, String asrText) {
        return DbUtil.inTransaction(conn -> doHandleOutcome(callId, answerType, dtmfKey, asrText));
    }

    private String doHandleOutcome(Long callId, String answerType, String dtmfKey, String asrText) {
        CallRecord call = guardianDao.findCall(callId);
        if (call == null) {
            return "外呼记录不存在";
        }
        if (!"待判定".equals(call.getJudgedStatus())) {
            return "该外呼已判定为「" + call.getJudgedStatus() + "」，幂等忽略本次回写";
        }
        boolean answered = !"未接".equals(answerType);
        JudgmentEngine.Result j = judgmentEngine.judge(answered, dtmfKey, asrText);

        guardianDao.updateCallResult(callId, answerType, asrText, dtmfKey, new Date());
        guardianDao.updateJudged(callId, j.status, j.level);

        Elderly elderly = elderlyDao.findById(call.getElderlyId());
        String chainResult = responsePathEngine.startChain(call, elderly, j);

        // 双信号交叉验证：外呼异常 + 当日吃药提醒未确认 → 追加生成异常事件
        if (j.level != JudgmentEngine.LEVEL_NORMAL) {
            try {
                crossCheckMedicine(call.getElderlyId());
            } catch (Exception ex) {
                System.err.println("[GuardianService] 双信号交叉验证失败：" + ex.getMessage());
            }
        }

        // 无回应：重拨作为并行动作，不阻塞升级链路
        if (j.level == JudgmentEngine.LEVEL_NO_RESPONSE
                && (call.getAttempt() == null || call.getAttempt() < MAX_ATTEMPT)) {
            Long redial = createCall(call.getElderlyId(), call.getAttempt() + 1);
            chainResult += "；已并行安排第 " + (call.getAttempt() + 1) + " 次重拨（记录 id=" + redial + "）";
        }
        return "判定结果：" + j.status + "（" + j.reason + "）。" + chainResult;
    }

    /** 超时升级扫描入口。 */
    public int upgradeSweep() {
        return responsePathEngine.upgradeSweep();
    }

    /**
     * 双信号交叉验证：当日“吃药提醒未确认”且“外呼异常”同时成立时，生成 A 链一级异常事件。
     * 两个条件缺一不可；同一老人当天最多生成一条交叉验证事件，避免重复。
     *
     * @param onlyElderlyId 仅检查指定老人；传 null 扫描全部
     * @return 新生成的事件数
     */
    public int crossCheckMedicine(Long onlyElderlyId) {
        Date now = new Date();
        Date dayStart = LedgerEngine.dayStart(now);
        Date dayEnd = LedgerEngine.addDays(dayStart, 1);
        List<Long> ids = new ArrayList<Long>();
        if (onlyElderlyId != null) {
            ids.add(onlyElderlyId);
        } else {
            ids = reminderDao.listUnconfirmedMedicineElderly(dayStart, dayEnd);
        }
        int created = 0;
        for (Long id : ids) {
            if (id == null) {
                continue;
            }
            if (!reminderDao.hasUnconfirmedMedicineToday(id, dayStart, dayEnd)
                    || !guardianDao.hasAbnormalCallToday(id, dayStart, dayEnd)
                    || guardianDao.existsCrossEventToday(id, dayStart, dayEnd)) {
                continue;
            }
            Elderly e = elderlyDao.findById(id);
            if (e == null) {
                continue;
            }
            String msg = responsePathEngine.startCrossCheckEvent(e, "今日吃药提醒未确认且当日外呼判定异常");
            System.out.println("[GuardianService] 双信号交叉验证 elderly=" + id + "：" + msg);
            created++;
        }
        return created;
    }

    /** 急救工单超时升级：核实超时 → 通知社区负责人；决策超时 → 再升级催办。 */
    public int escalateEmergencySweep() {
        return responsePathEngine.escalateEmergencySweep();
    }
}
