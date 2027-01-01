package com.community.servlet;

import com.community.util.WebUtil;
import org.json.JSONArray;
import org.json.JSONObject;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * AI 出题：反诈与养老服务知识题目生成（规则模板 + 随机组卷）。
 * 可扩展为调用大模型 API 生成，此处内置题库保证零成本演示。
 */
@WebServlet("/api/ai-questions")
public class AiQuestionServlet extends BaseServlet {

    private static final String[][] BANK = {
            {"接到自称“公检法”的电话，要求转账到“安全账户”，应该怎么做？", "配合转账", "立即挂断并拨打96110", "提供银行卡号", "先转一半", "B"},
            {"以下哪项属于虚假投资理财诈骗的典型话术？", "保本高收益、稳赚不赔", "风险自担", "长期持有", "分散投资", "A"},
            {"“冒充客服退款”诈骗中，对方通常不会要求你做什么？", "点击陌生链接", "屏幕共享", "报验证码", "出示身份证照片", "D"},
            {"居家养老补贴申请的第一步是什么？", "到居委会领取申请表", "网上提交身份证扫描件", "直接向平台转账", "找邻居担保", "A"},
            {"异地就医住院报销前需要做什么？", "在国家医保服务平台APP备案", "先自费全部费用", "联系社区管理员代报销", "无需任何操作", "A"},
            {"发现老人可能遭遇养老诈骗，最先应联系谁？", "社区网格员或拨打96110", "诈骗分子核实", "银行柜员私下处理", "等待老人自己醒悟", "A"},
            {"能人公益服务时长如何生成服务证明？", "完成服务并经居民确认后累计", "注册后自动生成", "管理员随意填写", "无需任何服务记录", "A"},
            {"平台生活服务的费用如何结算？", "直付入驻服务商", "平台资金池代收代付", "免费", "线下现金不给收据", "A"},
            {"平安守护外呼中，老人按数字键“2”代表什么？", "我没事", "要求助", "挂断", "听不清", "B"},
            {"系统是否会自动拨打120急救电话？", "会，自动拨打", "不会，由社区管理员核实后决策", "会，但需老人确认", "不确定", "B"},
    };

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        int count = WebUtil.paramInt(req, "count", 5);
        if (count <= 0) {
            count = 5;
        }
        if (count > BANK.length) {
            count = BANK.length;
        }
        okData(resp, paper(count));
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        JSONObject b = WebUtil.readJson(req);
        int count = b.optInt("count", WebUtil.paramInt(req, "count", 5));
        if (count <= 0 || count > BANK.length) {
            count = Math.min(BANK.length, Math.max(1, count));
        }
        JSONArray paper = paper(count);
        JSONObject data = new JSONObject();
        data.put("questions", paper);
        int score = 0;
        for (int i = 0; i < paper.length(); i++) {
            JSONObject q = paper.getJSONObject(i);
            String userAnswer = b.optString("a" + i, "");
            if (userAnswer.equalsIgnoreCase(q.optString("answer"))) {
                score++;
            }
            q.put("correct", q.optString("answer").equalsIgnoreCase(userAnswer));
        }
        data.put("score", score);
        data.put("total", paper.length());
        okData(resp, data);
    }

    /** 随机抽题并打乱选项顺序（简单洗牌）。 */
    private JSONArray paper(int count) {
        List<String[]> pool = new ArrayList<String[]>();
        Collections.addAll(pool, BANK);
        Collections.shuffle(pool);
        JSONArray arr = new JSONArray();
        int idx = 0;
        for (String[] item : pool) {
            if (idx >= count) {
                break;
            }
            JSONObject q = new JSONObject();
            q.put("no", idx + 1);
            q.put("title", item[0]);
            String answer = item[5];
            String[] labels = {"A", "B", "C", "D"};
            String[] contents = {item[1], item[2], item[3], item[4]};
            // 打乱选项但保留正确答案映射
            List<Integer> order = new ArrayList<Integer>();
            for (int i = 0; i < 4; i++) {
                order.add(i);
            }
            Collections.shuffle(order);
            JSONArray opts = new JSONArray();
            String correctLabel = "";
            for (int i = 0; i < 4; i++) {
                JSONObject o = new JSONObject();
                o.put("label", labels[i]);
                o.put("content", contents[order.get(i)]);
                if (labels[order.get(i)].equals(answer)) {
                    correctLabel = labels[i];
                }
                opts.put(o);
            }
            q.put("options", opts);
            q.put("answer", correctLabel);
            arr.put(q);
            idx++;
        }
        return arr;
    }
}
