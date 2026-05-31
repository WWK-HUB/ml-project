# Mistake Android App

这是智能复习系统的 Android 原生客户端，直接调用 Flask 后端的 `/api` 接口。

默认后端地址：

```text
https://ml-project-v54g.onrender.com
```

## 功能

- 用户登录、注册、退出登录
- 查看个人页、今日推荐复习、错题本、错题列表和错题详情
- 新建、编辑、删除错题本
- 新建、编辑、删除错题
- 上传、拍照、预览和删除错题图片
- 记录复习反馈、收藏重点题、查看学习统计
- 设置每日复习提醒

## 后端地址

API 地址在 `app/build.gradle` 的 `BuildConfig.API_BASE_URL` 中配置：

```gradle
buildConfigField "String", "API_BASE_URL", "\"https://ml-project-v54g.onrender.com\""
```

本地调试时可改成局域网地址或模拟器可访问的后端地址。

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

1. App 打开后应显示登录页，已登录时进入今日复习页。
2. 登录、注册、查看错题本、进入错题详情应能正常调用后端 API。
3. 上传图片后，错题详情应能显示图片。
4. 退出登录时即便网络异常，也应清除本地登录态并返回登录页。
