#!/usr/bin/env node
/**
 * 平安守护 · FreeSWITCH 外呼网关（零依赖，Node 18+）
 *
 * 作用：
 *   1) 接收本系统 HttpVoiceGateway 的 POST /call（JSON: callNo/phone/elderlyId/name）；
 *   2) 通过 ESL 让 FreeSWITCH 呼叫内网 SIP 软电话（默认 1001），接通后放提示音；
 *   3) 监听 DTMF 事件拿到老人按的 1/2，回传本项目 /api/call/callback 驱动判定。
 *
 * 启动：node sip-demo/fs-gateway.js
 * 可用环境变量覆盖：FS_HOST FS_PORT FS_PASS SIP_EXT NODE_PORT CALLBACK_URL CALLBACK_TOKEN
 */

const net = require('net');
const http = require('http');

const CFG = {
  fsHost: process.env.FS_HOST || '127.0.0.1',
  fsPort: Number(process.env.FS_PORT || 8021),
  fsPass: process.env.FS_PASS || 'ClueCon',
  sipExt: process.env.SIP_EXT || '1001',
  port: Number(process.env.NODE_PORT || 3001),
  callbackUrl: process.env.CALLBACK_URL || 'http://127.0.0.1:8080/WarmVillage/api/call/callback',
  callbackToken: process.env.CALLBACK_TOKEN || ''
};

let sock = null;
let authed = false;
let active = null; // { callNo, digits, answered }

function log() {
  console.log('[fs-gateway]', ...arguments);
}

function connectFs() {
  sock = net.createConnection({ host: CFG.fsHost, port: CFG.fsPort }, () => log('已连接 FreeSWITCH ESL'));
  sock.setEncoding('utf8');
  let buf = '';
  sock.on('data', (chunk) => {
    buf += chunk;
    let idx;
    while ((idx = buf.indexOf('\n\n')) >= 0) {
      const block = buf.slice(0, idx);
      buf = buf.slice(idx + 2);
      handleBlock(block);
    }
  });
  sock.on('close', () => {
    authed = false;
    log('ESL 连接断开，5 秒后重连');
    setTimeout(connectFs, 5000);
  });
  sock.on('error', (e) => log('ESL 错误：' + e.message));
}

function fsSend(cmd) {
  if (!sock || !authed) {
    log('ESL 未就绪，命令未发送：' + cmd);
    return false;
  }
  sock.write(cmd + '\n\n');
  return true;
}

function handleBlock(block) {
  const lines = block.split('\n');
  const headers = {};
  for (const line of lines) {
    const i = line.indexOf(':');
    if (i > 0) {
      headers[line.slice(0, i).trim()] = line.slice(i + 1).trim();
    }
  }
  const type = headers['Content-Type'] || '';

  if (type === 'auth/request') {
    sock.write('auth ' + CFG.fsPass + '\n\n');
    return;
  }
  if (block.startsWith('+OK accepted')) {
    authed = true;
    log('ESL 认证成功');
    fsSend('event plain DTMF CHANNEL_ANSWER CHANNEL_HANGUP_COMPLETE');
    return;
  }

  if (type === 'DTMF' && active) {
    const digit = headers['DTMF-Digit'] || '';
    if (digit) {
      active.digits += digit;
      active.answered = true;
      log('收到按键：' + digit + '（callNo=' + active.callNo + '）');
      // 老人只需按 1 位，收到即回传并结束通话
      reportActive('ANSWERED');
      fsSend('bgapi uuid_kill ' + active.uuid);
      active = null;
    }
    return;
  }
  if (type === 'CHANNEL_ANSWER' && active) {
    active.answered = true;
    return;
  }
  if (type === 'CHANNEL_HANGUP_COMPLETE' && active) {
    if (!active.answered) {
      log('未接听，回传无回应（callNo=' + active.callNo + '）');
      reportActive('NO_ANSWER');
    } else {
      // 接通但没按键：按“已接听、无有效回应”回传
      log('已接听但未按键，回传语音（callNo=' + active.callNo + '）');
      reportActive('ANSWERED');
    }
    active = null;
  }
}

function reportActive(state) {
  if (!active) {
    return;
  }
  const body = { callNo: active.callNo, state };
  if (state === 'ANSWERED' && active.digits) {
    body.dtmf = active.digits;
  }
  postCallback(body);
}

function postCallback(body) {
  const data = Buffer.from(JSON.stringify(body), 'utf8');
  const url = new URL(CFG.callbackUrl);
  const req = http.request({
    hostname: url.hostname,
    port: url.port || 80,
    path: url.pathname + url.search,
    method: 'POST',
    headers: {
      'Content-Type': 'application/json; charset=utf-8',
      'Content-Length': data.length,
      ...(CFG.callbackToken ? { 'X-Call-Token': CFG.callbackToken } : {})
    }
  }, (res) => {
    let out = '';
    res.on('data', (c) => (out += c));
    res.on('end', () => log('回调返回 HTTP ' + res.statusCode + '：' + out));
  });
  req.on('error', (e) => log('回调失败：' + e.message));
  req.write(data);
  req.end();
}

function placeCall(payload) {
  const callNo = payload.callNo;
  if (!callNo) {
    return { ok: false, message: '缺少 callNo' };
  }
  if (active) {
    return { ok: false, message: '上一次外呼仍在进行中' };
  }
  active = { callNo, digits: '', answered: false };
  const uuid = require('crypto').randomUUID();
  active.uuid = uuid;
  const ok = fsSend('bgapi originate {origination_uuid=' + uuid + ',callNo=' + callNo
    + ',originate_timeout=35,ignore_early_media=true}user/' + CFG.sipExt + ' 9001 XML default');
  if (!ok) {
    active = null;
    return { ok: false, message: 'FreeSWITCH ESL 未连接' };
  }
  log('已发起呼叫 ' + CFG.sipExt + '，callNo=' + callNo);
  return { ok: true, message: '已提交 FreeSWITCH 呼叫 SIP ' + CFG.sipExt };
}

http.createServer((req, res) => {
  if (req.method !== 'POST' || !req.url.startsWith('/call')) {
    res.writeHead(404, { 'Content-Type': 'application/json; charset=utf-8' });
    res.end(JSON.stringify({ ok: false, message: 'not found' }));
    return;
  }
  let body = '';
  req.on('data', (c) => (body += c));
  req.on('end', () => {
    let payload = {};
    try {
      payload = JSON.parse(body || '{}');
    } catch (e) {
      res.writeHead(400, { 'Content-Type': 'application/json; charset=utf-8' });
      res.end(JSON.stringify({ ok: false, message: 'JSON 解析失败' }));
      return;
    }
    const r = placeCall(payload);
    res.writeHead(r.ok ? 200 : 503, { 'Content-Type': 'application/json; charset=utf-8' });
    res.end(JSON.stringify(r));
  });
}).listen(CFG.port, () => log('HTTP 监听 ' + CFG.port + '，回调地址 ' + CFG.callbackUrl));

connectFs();
