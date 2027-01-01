// Vue CLI 配置：开发期把 /api 代理到 Tomcat 后端。
// 注意：IDE 以构件名 WarmVillage 部署（上下文 /WarmVillage），
// 独立部署 red.war 时上下文才是 /red；若改用独立 Tomcat 调试，把下方 target 改为 .../red。
// 生产构建产物直接输出到 Maven webapp 目录，随 war 一起部署到 /red/radmin/
module.exports = {
  // 生产用相对路径，index.html 里的静态资源随部署上下文自动解析（/WarmVillage/radmin/ 或 /red/radmin/）
  publicPath: process.env.NODE_ENV === 'production' ? './' : '/red/radmin/',
  outputDir: '../src/main/webapp/radmin',
  assetsDir: 'static',
  devServer: {
    host: '0.0.0.0',
    port: 8081,
    client: {
      overlay: {
        errors: true,
        warnings: false,
        // 过滤浏览器 ResizeObserver 良性循环告警（Element Plus 表格/布局调整时常见），只保留真正的运行时错误
        runtimeErrors: (error) => {
          const msg = (error && error.message) || '';
          return !/ResizeObserver loop/i.test(msg);
        }
      }
    },
    proxy: {
      '/api': {
        target: 'http://127.0.0.1:8080/WarmVillage',
        changeOrigin: true,
        // 后端 JSESSIONID 默认带上下文路径（/WarmVillage），而开发环境请求走 /api，
        // 浏览器不会回传该 Cookie 导致登录态丢失；这里统一改写为根路径。
        cookiePathRewrite: '/'
      },
      // 跌倒抓拍图片由后端返回带上下文的地址（/WarmVillage/uploads/...），开发期转发到 Tomcat
      '/WarmVillage': {
        target: 'http://127.0.0.1:8080',
        changeOrigin: true
      }
    }
  },
  configureWebpack: {
    resolve: {
      fallback: {}
    }
  }
};
