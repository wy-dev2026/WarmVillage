// 居民端：生产构建到 Maven webapp，随 red.war 部署到 /red/ruser/
// 开发代理目标与 IDE 部署上下文保持一致（IDE 构件名 WarmVillage 对应 /WarmVillage）；
// 若改用独立 Tomcat 的 red.war 调试，请把 target 改为 http://127.0.0.1:8080/red
module.exports = {
  // 生产用相对路径，index.html 里的静态资源随部署上下文自动解析（/WarmVillage/ruser/ 或 /red/ruser/）
  publicPath: process.env.NODE_ENV === 'production' ? './' : '/red/ruser/',
  outputDir: '../src/main/webapp/ruser',
  assetsDir: 'static',
  devServer: {
    host: '0.0.0.0',
    port: 8082,
    proxy: {
      '/api': {
        target: 'http://127.0.0.1:8080/WarmVillage',
        changeOrigin: true,
        // 后端 JSESSIONID 默认带上下文路径，开发环境请求走 /api，需改写为根路径才能带上会话
        cookiePathRewrite: '/'
      },
      // 跌倒抓拍等上传图片由后端返回带上下文的地址（/WarmVillage/uploads/...），开发期转发到 Tomcat
      '/WarmVillage': {
        target: 'http://127.0.0.1:8080',
        changeOrigin: true
      }
    }
  }
};
