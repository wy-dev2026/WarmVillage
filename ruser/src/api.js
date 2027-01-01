import axios from 'axios';

// 部署上下文由当前页面路径推断（/WarmVillage/ruser/ → /WarmVillage），
// 这样同一份构建产物在 IDE 的 /WarmVillage 与独立 war 的 /red 下都能用；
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

http.interceptors.response.use(
  (res) => {
    const body = res.data;
    // 后端业务错误以 HTTP 200 + {code,msg} 返回，必须在成功分支按业务码拦截
    if (body && typeof body === 'object' && body.code !== undefined && body.code !== 0) {
      if (body.code === 401 && !location.hash.startsWith('#/login')) {
        location.hash = '#/login';
      }
      return Promise.reject(new Error(body.msg || '请求失败'));
    }
    return body;
  },
  (err) => {
    const status = err.response ? err.response.status : 0;
    if (status === 401 && !location.hash.startsWith('#/login')) {
      location.hash = '#/login';
    }
    const msg = err.response && err.response.data ? err.response.data.msg : err.message;
    return Promise.reject(new Error(msg || '网络异常'));
  }
);

export default {
  get: (url, params) => http.get(url, { params }),
  post: (url, data, config) => http.post(url, data, config || {}),
  put: (url, data, config) => http.put(url, data, config || {}),
  patch: (url, params) => http.patch(url, null, { params }),
  del: (url, params) => http.delete(url, { params })
};
