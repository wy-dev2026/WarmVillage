import axios from 'axios';

// 会话由后端 HttpSession Cookie 维护，前端必须携带 withCredentials
// 部署上下文由当前页面路径推断（/WarmVillage/radmin/ → /WarmVillage），IDE 的 /WarmVillage 与 war 的 /red 都适用；
// 开发环境走 devServer 代理，后端上下文固定为 /WarmVillage。
const isProd = process.env.NODE_ENV === 'production';
const ctxMatch = location.pathname.match(/^(.*?)\/(ruser|radmin)\//);
export const serverContext = isProd ? (ctxMatch ? ctxMatch[1] : '') : '/WarmVillage';

const base = isProd ? serverContext + '/api' : '/api';

const http = axios.create({
  baseURL: base,
  timeout: 20000,
  withCredentials: true
});

// 后端业务错误（含 401/403）以 HTTP 200 + {code,msg} 返回，axios 不会进 error 分支，
// 必须在成功分支里按业务码拦截，否则调用方会拿到没有 data 的响应体而报错。
function handleAuthFailure(code, msg) {
  if (code === 401 && !location.hash.startsWith('#/login')) {
    location.hash = '#/login';
  }
  // 同一浏览器两端登录共用会话时，管理端会被家属/老人身份顶替，必须回到登录页重新认证
  if (code === 403 && msg && msg.indexOf('当前登录身份') === 0) {
    sessionStorage.removeItem('radmin_user');
    location.hash = '#/login';
  }
}

http.interceptors.response.use(
  (res) => {
    const body = res.data;
    // 文件导出返回 Blob，不做业务码解析
    if (body instanceof Blob) return body;
    if (body && typeof body === 'object' && body.code !== undefined && body.code !== 0) {
      handleAuthFailure(body.code, body.msg);
      return Promise.reject(new Error(body.msg || '请求失败'));
    }
    return body;
  },
  (err) => {
    const data = err.response && err.response.data;
    const status = err.response ? err.response.status : 0;
    const msg = data && data.msg ? data.msg : err.message;
    const code = data && data.code !== undefined ? data.code : status;
    handleAuthFailure(code, msg);
    return Promise.reject(new Error(msg || '网络异常'));
  }
);

export default {
  get: (url, params) => http.get(url, { params }),
  post: (url, data) => http.post(url, data),
  put: (url, data) => http.put(url, data),
  patch: (url, params) => http.patch(url, null, { params }),
  del: (url, params) => http.delete(url, { params }),
  upload: (url, formData) => http.post(url, formData, { timeout: 60000 }),
  // 文件导出（后端用 PUT + CSV 流）
  download: (url, params) => http.put(url, null, { params, responseType: 'blob' })
};
