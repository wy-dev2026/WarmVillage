package com.community.gateway;

import com.community.dao.ElderlyDao;
import com.community.dao.FallEventDao;
import com.community.dao.GuardianDao;
import com.community.entity.Elderly;
import com.community.entity.FallEvent;
import com.community.util.WebUtil;
import org.json.JSONObject;

import javax.servlet.AsyncContext;
import javax.servlet.AsyncEvent;
import javax.servlet.AsyncListener;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.PrintWriter;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * 管理端全局告警实时推送中心（SSE / Server-Sent Events）。
 *
 * 跌倒事件落库后由 FallVerifyServlet 调用 publishFall() 立即推送到所有在线管理员/网格员，
 * 无需管理员停留在「AI 平安守护」页，也无需前端轮询即可触发醒目弹窗、角标与声音提醒。
 * 断线由客户端 EventSource 自动重连；重连后 ready 事件带上当前未处理数与最新事件 id 供补漏。
 */
public final class AlertHub {

    private static final AlertHub INSTANCE = new AlertHub();

    private final CopyOnWriteArrayList<Client> clients = new CopyOnWriteArrayList<Client>();
    private final FallEventDao fallDao = new FallEventDao();
    private final ElderlyDao elderlyDao = new ElderlyDao();
    private final GuardianDao guardianDao = new GuardianDao();
    private ScheduledExecutorService heartbeat;

    private AlertHub() {
    }

    public static AlertHub getInstance() {
        return INSTANCE;
    }

    /** 订阅 SSE 长连接（仅 ADMIN / GRID）。 */
    public void subscribe(HttpServletRequest req, HttpServletResponse resp, WebUtil.UserBrief user) throws IOException {
        resp.setContentType("text/event-stream;charset=UTF-8");
        resp.setHeader("Cache-Control", "no-cache, no-transform");
        resp.setHeader("Connection", "keep-alive");
        resp.setHeader("X-Accel-Buffering", "no");
        resp.setCharacterEncoding("UTF-8");

        AsyncContext async = req.startAsync(req, resp);
        async.setTimeout(0); // 长连接不超时，靠心跳与异步监听回收
        PrintWriter out = async.getResponse().getWriter();

        final Client client = new Client(async, out, user);
        clients.add(client);
        async.addListener(new AsyncListener() {
            @Override public void onComplete(AsyncEvent e) { remove(client); }
            @Override public void onTimeout(AsyncEvent e) { remove(client); }
            @Override public void onError(AsyncEvent e) { remove(client); }
            @Override public void onStartAsync(AsyncEvent e) { }
        });

        // 首帧：告诉前端当前未处理告警数与最新事件 id，页面刚打开时也能显示角标
        send(client, "ready", summaryJson());
        startHeartbeat();
    }

    /**
     * 跌倒事件落库后调用：仅「疑似误报/异常」这类无急救工单、需网格员核实的事件推送 fall 告警。
     * 「真摔倒(已报警)」会生成急救工单并由 startEmergency() 统一推送 emergency，避免重复弹窗；
     * 「已排除」的正常躺卧/正常不打扰管理员。
     */
    public void publishFall(FallEvent f, String message, String photoUrlWithContext) {
        if (f == null || f.status == null || !"待核实".equals(f.status)) {
            return;
        }
        Elderly e = f.elderlyId == null ? null : elderlyDao.findById(f.elderlyId);
        JSONObject o = new JSONObject();
        o.put("kind", "fall");
        o.put("id", f.id == null ? 0 : f.id);
        o.put("elderlyId", f.elderlyId == null ? 0 : f.elderlyId);
        o.put("elderlyName", e == null ? "" : e.getName());
        o.put("address", e == null || e.getAddress() == null ? "" : e.getAddress());
        o.put("phone", e == null || e.getPhone() == null ? "" : e.getPhone());
        o.put("motionFall", f.motionFall != null && f.motionFall == 1);
        o.put("visionPosture", f.visionPosture == null ? "" : f.visionPosture);
        o.put("visionMock", f.visionMock != null && f.visionMock == 1);
        o.put("verifyResult", f.verifyResult == null ? "" : f.verifyResult);
        o.put("status", f.status == null ? "" : f.status);
        o.put("photoUrl", photoUrlWithContext == null ? "" : photoUrlWithContext);
        o.put("ticketId", f.ticketId == null ? JSONObject.NULL : f.ticketId);
        o.put("eventId", f.eventId == null ? JSONObject.NULL : f.eventId);
        o.put("message", message == null ? "" : message);
        o.put("unhandled", unhandledCount());
        o.put("ts", System.currentTimeMillis());
        broadcast("fall", o);
    }

    /**
     * 紧急信号统一入口（一键求助 / 报平安高危词 / 按键2 / 跌倒真摔倒）：
     * 由 ResponsePathEngine.startEmergency() 生成急救工单后立即调用，实时推送给所有在线管理员/网格员。
     */
    public void publishEmergency(Elderly e, String reason, Long ticketId) {
        JSONObject o = new JSONObject();
        o.put("kind", "emergency");
        o.put("id", ticketId == null ? 0 : ticketId);
        o.put("ticketId", ticketId == null ? JSONObject.NULL : ticketId);
        o.put("elderlyId", e == null ? 0 : e.getId());
        o.put("elderlyName", e == null ? "" : e.getName());
        o.put("address", e == null || e.getAddress() == null ? "" : e.getAddress());
        o.put("phone", e == null || e.getPhone() == null ? "" : e.getPhone());
        o.put("verifyResult", "紧急求助");
        o.put("status", "未闭环");
        o.put("message", reason == null ? "紧急信号，请社区管理员立即核实处理" : reason);
        o.put("photoUrl", "");
        o.put("unhandled", unhandledCount());
        o.put("ts", System.currentTimeMillis());
        broadcast("emergency", o);
    }

    /** 管理员确认/处理后广播最新未处理数，同步所有在线端角标。 */
    public void broadcastSummary() {
        broadcast("summary", summaryJson());
    }

    public JSONObject summaryJson() {
        JSONObject o = new JSONObject();
        o.put("unhandled", unhandledCount());
        o.put("online", clients.size());
        o.put("ts", System.currentTimeMillis());
        return o;
    }

    /**
     * 未处理的有效告警总数（统一口径）：
     *   未闭环急救工单（一键求助/报平安紧急/按键2/跌倒真摔倒，均生成工单）
     * + 未处理的跌倒核实事件（待核实：疑似误报/异常直派网格员，无工单）
     * 排除“已排除”的正常躺卧/正常，且真摔倒只按工单计一次、不重复计数。
     */
    public long unhandledCount() {
        try {
            return guardianDao.countTickets(null, "未闭环", null)
                    + fallDao.count(null, null, true, "待核实", null);
        } catch (Exception ex) {
            return 0;
        }
    }

    private void broadcast(String event, JSONObject data) {
        for (Client c : clients) {
            if (!send(c, event, data)) {
                remove(c);
            }
        }
    }

    /** 返回 false 表示连接已失效，需要移除。 */
    private boolean send(Client c, String event, JSONObject data) {
        try {
            synchronized (c.out) {
                c.out.write("event: " + event + "\ndata: " + data.toString() + "\n\n");
                c.out.flush();
            }
            return true;
        } catch (Exception ex) {
            return false;
        }
    }

    private void remove(Client c) {
        if (!clients.remove(c)) {
            return;
        }
        try {
            c.async.complete();
        } catch (Exception ignored) {
        }
    }

    private synchronized void startHeartbeat() {
        if (heartbeat != null) {
            return;
        }
        heartbeat = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "alert-sse-heartbeat");
            t.setDaemon(true);
            return t;
        });
        heartbeat.scheduleAtFixedRate(this::ping, 20, 20, TimeUnit.SECONDS);
    }

    private void ping() {
        for (Client c : clients) {
            try {
                synchronized (c.out) {
                    c.out.write(": ping\n\n");
                    c.out.flush();
                }
            } catch (Exception ex) {
                remove(c);
            }
        }
    }

    private static final class Client {
        final AsyncContext async;
        final PrintWriter out;
        final WebUtil.UserBrief user;

        Client(AsyncContext async, PrintWriter out, WebUtil.UserBrief user) {
            this.async = async;
            this.out = out;
            this.user = user;
        }
    }
}
