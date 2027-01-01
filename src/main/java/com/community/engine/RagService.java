package com.community.engine;

import com.community.dao.KbDao;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 智能客服 RAG 引擎：知识库分块检索（BM25 思路）+ 生成式回答。
 * <p>
 * 链路：问题 → 中文二元分词 → 检索 Top 片段 →（配置大模型时）大模型基于片段生成，
 * 未配置时用抽取式生成兜底 → 返回答案与引用来源。优先依据知识库回答；未命中时允许大模型用通用常识回答，
 * 但必须注明「以下内容来自通用常识，仅供参考」，社区政策类本地信息不得编造。
 */
public class RagService {

    /** 引用来源。 */
    public static class Citation {
        public long docId;
        public String category;
        public String title;
        public String sourceType;
        public String snippet;
        public double score;
    }

    /** 一次问答结果。 */
    public static class Result {
        public String answer;
        public String hitType;
        public List<Citation> citations = new ArrayList<Citation>();
        public long tookMs;
        public int kbSize;
        public boolean llm;
    }

    private static class Doc {
        long id;
        String category;
        String title;
        String content;
        String keywords;
        String sourceType;
    }

    private static class Chunk {
        Doc doc;
        String text;
        int len;
        double score;
        Map<String, Integer> tf = new HashMap<String, Integer>();
        Set<String> titleTerms = new HashSet<String>();
        Set<String> kwTerms = new HashSet<String>();
    }

    private static class Scored {
        Chunk chunk;
        double score;

        Scored(Chunk chunk, double score) {
            this.chunk = chunk;
            this.score = score;
        }
    }

    private static final Pattern ASCII_WORD = Pattern.compile("[a-zA-Z0-9]{2,}");
    private static final Set<String> STOP = new HashSet<String>(Arrays.asList(
            "怎么", "如何", "什么", "哪些", "可以", "能否", "需要", "请问", "告诉", "一下",
            "我们", "你们", "这个", "那个", "是不", "不是", "吗", "呢", "的", "了", "和",
            "与", "及", "在", "是", "我", "你", "他", "她", "它", "们", "个", "要", "想",
            "能", "会", "请", "问", "问题", "关于", "哪些", "有没", "有什", "么办", "怎样"));

    private final KbDao dao = new KbDao();
    private volatile List<Chunk> chunks;
    private volatile long loadedAt;
    private volatile int docCount;

    private final String llmUrl;
    private final String llmKey;
    private final String llmModel;

    public RagService(String llmUrl, String llmKey, String llmModel) {
        this.llmUrl = trim(llmUrl);
        this.llmKey = trim(llmKey);
        this.llmModel = trim(llmModel).isEmpty() ? "gpt-4o-mini" : trim(llmModel);
    }

    // ---------------- 对外能力 ----------------

    public Result answer(String question) {
        long start = System.currentTimeMillis();
        Result r = new Result();
        List<Chunk> hits = retrieve(question, 4);
        r.kbSize = docCount;
        if (hits.isEmpty()) {
            if (llmEnabled()) {
                try {
                    String text = callLlmGeneral(question);
                    if (text != null && text.trim().length() > 0) {
                        r.answer = text.trim();
                        r.hitType = "通用常识";
                        r.llm = true;
                        r.tookMs = System.currentTimeMillis() - start;
                        return r;
                    }
                } catch (Exception ignored) {
                    // 大模型不可用时给出兜底提示
                }
            }
            r.answer = "我在社区知识库里暂时没有找到与您问题直接相关的内容。您可以这样问我："
                    + "怎么申请居家养老补贴？医保报销需要哪些材料？生活服务怎么下单？平安守护没接听会怎样？";
            r.hitType = "未命中";
            r.tookMs = System.currentTimeMillis() - start;
            return r;
        }

        for (Chunk c : hits) {
            Citation ci = new Citation();
            ci.docId = c.doc.id;
            ci.category = c.doc.category;
            ci.title = c.doc.title;
            ci.sourceType = c.doc.sourceType;
            ci.score = Math.round(c.score * 100) / 100.0;
            ci.snippet = bestSentences(question, c.text, 1);
            if (ci.snippet.length() > 140) {
                ci.snippet = ci.snippet.substring(0, 140) + "…";
            }
            r.citations.add(ci);
        }

        if (llmEnabled()) {
            try {
                String text = callLlm(question, hits);
                if (text != null && text.trim().length() > 0) {
                    r.answer = text.trim();
                    r.hitType = "大模型RAG";
                    r.llm = true;
                }
            } catch (Exception ignored) {
                // 大模型不可用时退回抽取式生成，保证可用
            }
        }
        if (r.answer == null) {
            r.answer = localAnswer(question, hits);
            r.hitType = "RAG生成";
        }
        r.tookMs = System.currentTimeMillis() - start;
        return r;
    }

    /** 常见问题（问题模板，不是固定答案）。 */
    public List<String> hotQuestions() {
        return Arrays.asList(
                "健康中心怎么记录血压血糖？",
                "社区养老院可以预约哪些服务？",
                "邻里互助的公共报修怎么处理？",
                "平安守护报平安和摔倒检测怎么用？",
                "反诈防骗的截图识别怎么用？",
                "居家养老补贴怎么申请？");
    }

    public boolean llmEnabled() {
        return llmKey != null && llmKey.length() > 0;
    }

    public Map<String, Object> kbOverview(int limit) {
        index();
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("total", dao.total());
        m.put("categories", dao.categoryStats());
        m.put("docs", dao.listBrief(limit));
        return m;
    }

    // ---------------- 索引与检索 ----------------

    private List<Chunk> index() {
        long now = System.currentTimeMillis();
        if (chunks != null && now - loadedAt < 60000L) {
            return chunks;
        }
        synchronized (this) {
            if (chunks != null && now - loadedAt < 60000L) {
                return chunks;
            }
            dao.ensureSeeded();
            List<Map<String, Object>> docs = dao.listAll();
            List<Chunk> list = new ArrayList<Chunk>();
            for (Map<String, Object> row : docs) {
                Doc d = new Doc();
                d.id = num(row.get("id"));
                d.category = str(row.get("category"));
                d.title = str(row.get("title"));
                d.content = str(row.get("content"));
                d.keywords = str(row.get("keywords"));
                d.sourceType = str(row.get("source_type"));
                for (String part : splitChunks(d.content)) {
                    Chunk c = new Chunk();
                    c.doc = d;
                    c.text = d.title + "\n" + part;
                    c.len = c.text.length();
                    for (String t : tokenize(c.text)) {
                        Integer old = c.tf.get(t);
                        c.tf.put(t, old == null ? 1 : old + 1);
                    }
                    c.titleTerms.addAll(tokenize(d.title));
                    c.kwTerms.addAll(tokenize(d.keywords));
                    list.add(c);
                }
            }
            chunks = list;
            docCount = docs.size();
            loadedAt = now;
            return list;
        }
    }

    private List<Chunk> retrieve(String question, int topN) {
        List<Chunk> idx = index();
        Map<String, Integer> q = new LinkedHashMap<String, Integer>();
        for (String t : tokenize(question)) {
            Integer old = q.get(t);
            q.put(t, old == null ? 1 : old + 1);
        }
        if (q.isEmpty() || idx.isEmpty()) {
            return Collections.emptyList();
        }
        int n = idx.size();
        double avg = 0;
        for (Chunk c : idx) {
            avg += c.len;
        }
        avg = avg / n;
        if (avg <= 0) {
            avg = 1;
        }
        Map<String, Integer> df = new HashMap<String, Integer>();
        for (String t : q.keySet()) {
            int d = 0;
            for (Chunk c : idx) {
                if (c.tf.containsKey(t)) {
                    d++;
                }
            }
            df.put(t, d);
        }

        double k1 = 1.2, b = 0.7;
        List<Scored> list = new ArrayList<Scored>();
        for (Chunk c : idx) {
            double score = 0;
            for (Map.Entry<String, Integer> e : q.entrySet()) {
                String term = e.getKey();
                Integer tf = c.tf.get(term);
                if (tf == null) {
                    continue;
                }
                int dfv = df.get(term) == null ? 0 : df.get(term);
                double idf = Math.log(1 + (n - dfv + 0.5) / (dfv + 0.5));
                score += idf * (tf * (k1 + 1)) / (tf + k1 * (1 - b + b * c.len / avg));
                if (c.titleTerms.contains(term)) {
                    score += idf * 0.9;
                }
                if (c.kwTerms.contains(term)) {
                    score += idf * 1.2;
                }
            }
            if (score > 0) {
                list.add(new Scored(c, score));
            }
        }
        if (list.isEmpty()) {
            return Collections.emptyList();
        }
        Collections.sort(list, new Comparator<Scored>() {
            @Override
            public int compare(Scored a, Scored b) {
                return Double.compare(b.score, a.score);
            }
        });

        double best = list.get(0).score;
        List<Chunk> out = new ArrayList<Chunk>();
        Map<Long, Integer> perDoc = new HashMap<Long, Integer>();
        for (Scored s : list) {
            if (s.score < best * 0.3 || s.score < 0.8) {
                break;
            }
            Integer used = perDoc.get(s.chunk.doc.id);
            if (used != null) {
                continue;
            }
            perDoc.put(s.chunk.doc.id, 1);
            s.chunk.score = s.score;
            out.add(s.chunk);
            if (out.size() >= topN) {
                break;
            }
        }
        return out;
    }

    // ---------------- 生成 ----------------

    private String localAnswer(String question, List<Chunk> hits) {
        StringBuilder sb = new StringBuilder("根据社区知识库，为您整理如下：\n");
        int i = 1;
        for (Chunk c : hits) {
            String body = c.text;
            int nl = body.indexOf('\n');
            if (nl >= 0) {
                body = body.substring(nl + 1);
            }
            String sentence = bestSentences(question, body, 2);
            sb.append(i).append(". 【").append(c.doc.category).append('·').append(c.doc.title).append("】")
                    .append(sentence).append('\n');
            i++;
            if (sb.length() > 520) {
                break;
            }
        }
        sb.append("以上内容摘自社区知识库，具体以社区居委会最新通知为准；如需人工协助，请联系网格员或到社区服务大厅。");
        return sb.toString();
    }

    /** 从正文中挑选与问题最相关的若干句（保持原顺序）。 */
    private String bestSentences(String question, String text, int limit) {
        String[] parts = text.split("[。！？；\n]");
        final Map<String, Integer> q = new HashMap<String, Integer>();
        for (String t : tokenize(question)) {
            Integer old = q.get(t);
            q.put(t, old == null ? 1 : old + 1);
        }
        List<int[]> rank = new ArrayList<int[]>(); // {index, score}
        List<String> sentences = new ArrayList<String>();
        for (int i = 0; i < parts.length; i++) {
            String s = parts[i].trim();
            if (s.length() < 6) {
                continue;
            }
            int score = 0;
            for (String t : tokenize(s)) {
                Integer w = q.get(t);
                if (w != null) {
                    score += w;
                }
            }
            sentences.add(s);
            rank.add(new int[]{sentences.size() - 1, score});
        }
        if (sentences.isEmpty()) {
            return text.length() > 120 ? text.substring(0, 120) + "…" : text;
        }
        Collections.sort(rank, new Comparator<int[]>() {
            @Override
            public int compare(int[] a, int[] b) {
                return b[1] - a[1];
            }
        });
        int take = Math.min(limit, rank.size());
        List<Integer> picked = new ArrayList<Integer>();
        for (int i = 0; i < take; i++) {
            picked.add(rank.get(i)[0]);
        }
        Collections.sort(picked);
        StringBuilder sb = new StringBuilder();
        for (int idx : picked) {
            if (sb.length() > 0) {
                sb.append("；");
            }
            sb.append(sentences.get(idx));
        }
        return sb.toString();
    }

    // ---------------- 大模型（OpenAI 兼容） ----------------

    private static final String SYSTEM_RAG = "你是幸福里社区智慧服务客服，面向社区老人和家属。"
            + "优先依据用户提供的【资料】回答，不得编造政策、金额、电话等本地信息；"
            + "资料与问题无关或不足以回答时：属于生活常识的可直接用通用常识回答，并在开头单独一行注明"
            + "「以下内容来自通用常识，仅供参考」；属于社区业务的要说明知识库暂未收录，并建议联系社区居委会或网格员。"
            + "用简洁、口语化、分点的中文回答，控制在 300 字以内。";

    private static final String SYSTEM_GENERAL = "你是幸福里社区智慧服务客服，面向社区老人和家属。"
            + "社区知识库没有检索到与该问题直接相关的资料。"
            + "如果问题属于日常生活常识（饮食做法、养生保健、家电使用、防骗防盗、天气出行等），"
            + "请用通俗易懂、分点的中文回答，并在开头单独一行注明「以下内容来自通用常识，仅供参考」。"
            + "如果问题涉及社区政策、补贴金额、办事材料、社区电话等本地信息，不要编造，"
            + "直接说明知识库暂未收录，建议联系社区居委会或网格员确认。"
            + "不做疾病诊断和用药建议，涉及健康问题请建议及时就医。回答控制在 300 字以内。";

    private String callLlm(String question, List<Chunk> hits) throws IOException {
        JSONArray messages = new JSONArray();
        JSONObject system = new JSONObject();
        system.put("role", "system");
        system.put("content", SYSTEM_RAG);
        JSONObject user = new JSONObject();
        user.put("role", "user");
        StringBuilder sb = new StringBuilder("【资料】\n");
        int i = 1;
        for (Chunk c : hits) {
            sb.append('[').append(i++).append("]（").append(c.doc.category).append('·')
                    .append(c.doc.title).append("）\n").append(c.text).append('\n');
        }
        sb.append("\n【问题】").append(question);
        user.put("content", sb.toString());
        messages.put(system);
        messages.put(user);
        return chat(messages);
    }

    /** 知识库未命中时，允许大模型用通用常识回答（带免责说明）。 */
    private String callLlmGeneral(String question) throws IOException {
        JSONArray messages = new JSONArray();
        JSONObject system = new JSONObject();
        system.put("role", "system");
        system.put("content", SYSTEM_GENERAL);
        JSONObject user = new JSONObject();
        user.put("role", "user");
        user.put("content", question);
        messages.put(system);
        messages.put(user);
        return chat(messages);
    }

    private String chat(JSONArray messages) throws IOException {
        JSONObject body = new JSONObject();
        body.put("model", llmModel);
        body.put("messages", messages);
        body.put("temperature", 0.3);
        body.put("max_tokens", 600);

        String url = llmUrl;
        if (!url.endsWith("/chat/completions")) {
            url = url.endsWith("/") ? url + "chat/completions" : url + "/chat/completions";
        }
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(6000);
        conn.setReadTimeout(25000);
        conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
        conn.setRequestProperty("Authorization", "Bearer " + llmKey);
        conn.setDoOutput(true);
        OutputStream os = conn.getOutputStream();
        os.write(body.toString().getBytes(StandardCharsets.UTF_8));
        os.close();
        int code = conn.getResponseCode();
        InputStream in = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
        BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        StringBuilder resp = new StringBuilder();
        String line;
        while ((line = br.readLine()) != null) {
            resp.append(line);
        }
        br.close();
        if (code >= 400) {
            return null;
        }
        JSONObject o = new JSONObject(resp.toString());
        JSONArray choices = o.optJSONArray("choices");
        if (choices == null || choices.length() == 0) {
            return null;
        }
        JSONObject msg = choices.getJSONObject(0).optJSONObject("message");
        return msg == null ? null : msg.optString("content", null);
    }

    // ---------------- 工具 ----------------

    private static List<String> splitChunks(String content) {
        List<String> out = new ArrayList<String>();
        if (content == null || content.trim().isEmpty()) {
            return out;
        }
        StringBuilder cur = new StringBuilder();
        for (String line : content.split("\n")) {
            String l = line.trim();
            if (l.isEmpty()) {
                continue;
            }
            if (cur.length() > 0 && cur.length() + l.length() > 180) {
                out.add(cur.toString());
                cur.setLength(0);
            }
            if (cur.length() > 0) {
                cur.append('\n');
            }
            cur.append(l);
        }
        if (cur.length() > 0) {
            out.add(cur.toString());
        }
        return out;
    }

    private static List<String> tokenize(String text) {
        List<String> out = new ArrayList<String>();
        if (text == null || text.isEmpty()) {
            return out;
        }
        String norm = text.replaceAll("[\\s\\p{Punct}，。！？、；：“”‘’（）《》【】·…—￥%]", "");
        for (int i = 0; i + 1 < norm.length(); i++) {
            String gram = norm.substring(i, i + 2);
            if (!STOP.contains(gram)) {
                out.add(gram);
            }
        }
        Matcher m = ASCII_WORD.matcher(text);
        while (m.find()) {
            out.add(m.group().toLowerCase());
        }
        return out;
    }

    private static String str(Object o) {
        return o == null ? "" : String.valueOf(o);
    }

    private static long num(Object o) {
        return o instanceof Number ? ((Number) o).longValue() : 0L;
    }

    private static String trim(String s) {
        return s == null ? "" : s.trim();
    }
}
