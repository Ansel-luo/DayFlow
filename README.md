# 日序 DayFlow

本地运行的 Android 日程 / 学习规划应用。纯 Java 实现，使用原生 Android API，不需要 Gradle 和 AndroidX。

当前版本：**v4.9.0**  
包名：`com.luohaowen.dayflow`  
最低 Android：API 26（Android 8.0）  
目标 SDK：API 34

## 功能概览

- 四个主页面：待办·未计划 / 日程 / 统计 / 设置
- 真双页横向预览：拖动时当前页和相邻页同时跟随手指，松手吸附
- 底部导航固定，点击直接切页、无转场
- 日程支持范围任务、定时闹钟、学习任务和普通任务
- 范围学习必须通过开始确认和数学题后才开始计时
- 认真学习复盘、认真学习控制页、延后、手动结束、休息
- 随时任务计时，结束后才加入日程
- 随机抽查、到点闹钟、后台强提醒
- 夜间强制安排第二天计划
- 未计划任务、待办、总目标、回收站
- 周 / 月 / 年统计和常用事件统计
- 自动免打扰、壁纸透明度和主界面壁纸设置

## 项目结构

```text
AndroidManifest.xml   应用清单
build.ps1             无 Gradle 的 Windows 构建脚本
src/                  纯 Java 源码
res/                  Android 资源
docs/DEVELOPMENT.md   架构说明、双页预览实现和使用注意
```

## 构建环境

- Windows PowerShell
- JDK 17
- Android SDK Platform 34
- Android build-tools 34.0.0

脚本会优先使用环境变量 `ANDROID_SDK_ROOT` 或 `ANDROID_HOME`；没有设置时默认使用 `D:\AndroidSdk`。

构建：

```powershell
powershell -ExecutionPolicy Bypass -File .\build.ps1 -Clean
```

构建过程：

1. `aapt2 compile` 编译资源
2. `aapt2 link` 生成资源包和 R.java
3. `javac` 编译 Java，使用 UTF-8
4. `d8` 转成 dex
5. `zipalign`
6. `apksigner` 签名并验证

第一次构建时会在 `keystore/` 生成一个本地调试签名密钥。调试密钥属于本机测试使用，不应作为正式发布密钥。

## 关键实现

- `PagerHostActivity` 继承 `ActivityGroup`，用 `singleActivityMode=false` 同时承载四个主页面。
- `PagedScrollView` 基于 `HorizontalScrollView` 实现真实双页拖动和松手吸附。
- 卡片触摸不会被分页容器抢走；从卡片开始的手势仍归卡片。
- 四个原页面通过 `pager_hosted=true` 以本地页面运行，隐藏各自底部导航，由宿主统一提供固定底部导航。
- 原有的范围学习、抽查、定时闹钟、夜间规划、回收站和统计逻辑继续按各自 Activity / Service / Receiver 工作。
- SQLite 数据表、版本号、通知渠道和日期逻辑保留在原实现中。

## 给使用 GPT 修改代码的人

先读 `README.md` 和 `docs/DEVELOPMENT.md`。

这个项目没有 Gradle，不要改写成 Kotlin 或 Gradle 项目；也不要为了一个界面改造引入 AndroidX 依赖。修改后请：

1. 构建 APK，确认 `build.ps1` 通过。
2. 在模拟器或真机检查四个主页面、真双页滑动、卡片手势和底部导航。
3. 检查学习、抽查、定时闹钟、夜间规划、回收站和统计有没有回归。
4. 记录改了哪些文件、哪些行为需要重新测试。
5. 不要把测试数据、个人数据、录屏文件和签名密钥提交到仓库。

## 当前仓库内容说明

本仓库只放源码、资源、构建脚本和开发说明。本地测试录屏、截图、APK、数据库和调试签名没有提交到仓库。

项目内原有的用户日程数据不在源码中；重新安装或换签名时，请先备份设备上的应用数据。
