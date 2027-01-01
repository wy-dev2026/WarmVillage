package com.community.servlet;

import com.community.dao.NoticeDao;
import com.community.entity.Notice;
import com.community.util.JsonUtil;
import com.community.util.WebUtil;
import org.json.JSONArray;
import org.json.JSONObject;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;

/**
 * 政策宣传与办事指南：养老补贴、医保报销的政策解读 + 提交步骤指引。
 * 平台不收集材料、不做审批、不存敏感证件信息。
 */
@WebServlet("/api/policies")
public class PolicyServlet extends BaseServlet {

    private final NoticeDao noticeDao = new NoticeDao();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        JSONObject data = new JSONObject();
        JSONArray subsidy = new JSONArray();
        for (Notice n : noticeDao.listByType("政策宣传")) {
            subsidy.put(JsonUtil.fromBean(n));
        }
        JSONArray antiFraud = new JSONArray();
        for (Notice n : noticeDao.listByType("反诈科普")) {
            antiFraud.put(JsonUtil.fromBean(n));
        }
        data.put("subsidyPolicies", subsidy);
        JSONArray documents = new JSONArray();
        for (Notice n : noticeDao.listByType("政策文件")) {
            documents.put(JsonUtil.fromBean(n));
        }
        data.put("documents", documents);
        data.put("antiFraud", antiFraud);
        data.put("guides", guides());
        data.put("statement", "本平台仅提供政策解读与办事步骤指引，不收集身份证、病历等敏感材料，"
                + "不做在线审批；请按指引前往社区居委会或政务大厅办理。");
        okData(resp, data);
    }

    private JSONArray guides() {
        JSONArray arr = new JSONArray();
        arr.put(guide("居家养老补贴", "社区居委会民政窗口",
                "1. 到社区居委会领取《居家养老补贴申请表》；\n2. 网格员入户核实居住情况；\n3. 街道民政科初审、区民政局复审；\n4. 次月发放至社保卡金融账户。",
                "身份证、户口本、社保卡"));
        arr.put(guide("医保门诊/住院报销", "定点医院医保窗口",
                "1. 门诊持医保电子凭证直接结算；\n2. 住院出院时在医保窗口即时结算；\n3. 异地就医提前在国家医保服务平台APP备案。",
                "医保电子凭证或社保卡、诊断证明、费用清单"));
        arr.put(guide("能人公益服务时长与服务证明", "社区智慧服务平台 / 能人工作台",
                "1. 居民登记为社区能人；\n2. 在「能人工作台」按技能接单；\n3. 上门服务后上传服务记录；\n4. 居民确认完成后累计公益时长，可下载服务记录证明。",
                "无需纸质材料"));
        return arr;
    }

    private JSONObject guide(String title, String place, String steps, String materials) {
        JSONObject o = new JSONObject();
        o.put("title", title);
        o.put("place", place);
        o.put("steps", steps);
        o.put("materials", materials);
        return o;
    }
}
