# Mistake WebView Android App

这是一个最小 Android WebView 壳，用来加载已经部署到 Render 的 Flask 错题管理系统：

https://ml-project-v54g.onrender.com

## 功能

- App 启动后直接加载 Render 网站。
- 不显示浏览器地址栏。
- 网页内部跳转继续在 App 内打开。
- 已启用 JavaScript。
- 已启用 DOM Storage。
- 已添加 `INTERNET` 权限。
- 安卓返回键优先返回 WebView 上一页，没有上一页时退出 App。

## 运行

1. 用 Android Studio 打开当前 `android-app` 目录。
2. 等待 Gradle Sync 完成。
3. 选择模拟器或已连接的 Android 手机。
4. 点击 Android Studio 顶部的 Run。

也可以在当前目录执行：

```powershell
.\gradlew.bat :app:assembleDebug
```

生成的 debug APK 会在：

```text
app/build/outputs/apk/debug/app-debug.apk
```

## 验证

1. App 打开后应直接显示错题管理系统首页或登录页。
2. 点击登录、注册、进入错题本等链接，应仍然停留在 App 内。
3. 登录后进入二级页面，按安卓返回键，应返回上一页。
4. 在首页继续按返回键，应退出 App。
