# DayFlow 开发说明

## 技术结构

- `MainActivity`：日程页，显示目标、七天日期条、学习/普通日程和日期切换。
- `UnplannedActivity`：待办·未计划页。
- `StatsActivity`：周 / 月 / 年 / 常用事件统计。
- `SettingsActivity`：壁纸、透明度、自动免打扰、夜间强制安排等设置。
- `PagerHostActivity`：四个主页面的宿主，使用 `ActivityGroup`。
- `PagedScrollView`：横向分页容器，负责跟手拖动、相邻页实时露出、松手吸附。
- `EventDb`：SQLite 数据库和所有查询、状态更新。
- `ReminderScheduler` / `ReminderReceiver` / `StartGateService`：提醒、开始确认、计时与后台强提醒。
- `CheckinService` / `CheckinActivity`：学习抽查。
- `StudyTimerActivity`：学习/随时任务计时页。
- `StudyControlActivity`：认真学习控制页，只有延后、手动结束、休息三个操作。
- `ReviewActivity`：认真学习复盘页，写实际学习分钟，任务打断。

## 四页双页预览

`PagerHostActivity` 的构造函数传入 `super(false)`，让四个本地 Activity 同时存活：

1. `UnplannedActivity`
2. `MainActivity`
3. `StatsActivity`
4. `SettingsActivity`

宿主把每个本地 Activity 的 Window DecorView 加入固定宽度的页面容器。`PagedScrollView` 在非卡片起点横向拖动时直接改变 `scrollX`，因此拖动过程中当前页与相邻页会同时出现在屏幕上；松手根据拖动距离和方向吸附到最近页。

底部导航属于宿主，不在页面内部；点击时使用 `scrollTo`，没有转场动画。

`PageActivity` 在 `pager_hosted=true` 时：

- 不绑定原来的底部导航；
- 隐藏自己的底部导航和返回按钮；
- 不执行原来的单页拖动逻辑；
- 保留页面内点击、卡片手势、下拉回收站和页面数据刷新。

## 不能破坏的手势约定

- 从卡片开始的左右滑归卡片，不归分页容器。
- 滑块独占横向拖动，纵向滚动一旦开始便交给内部列表。页头和空白处的横向手势归分页容器。
- 底部导航固定不跟随页面移动。
- 底部导航点击直接切页，无滑动转场。
- 主页面顶部下拉仍进入回收站。

## 业务约定

- 范围学习到点先弹数学确认页，答对并确认后在后台计时，常驻通知打开学习控制页。
- 定时学习可提前启动。手动启动时取消原闹钟，到点广播不能重置正在运行的计时。
- 待办或未计划任务只在保存日程或启动随时任务后移出列表。取消、改选常用任务时保留原候选项。
- 未确认开始时结束闹钟仍要响，结束时强制复盘，学习时间为 0 且输入锁定。
- 随时任务开始时只计时，不进入当天日程；结束并记录后才加入日程。
- 卡片右侧占比进入复盘，卡片中间进入认真学习控制页。
- 控制页只保留延后、手动结束、休息。
- 学习任务手动结束和到点结束都需要填写实际分钟数。只有到点强制复盘会响铃。无固定时长的任务以累计计时分钟为上限，暂停不累计，范围学习还要扣除休息。
- 学习免打扰按任务时间计算，在每个起止边界重新合并活动时段。已有的系统免打扰优先。
- 可选的 ScheduleService 通过前台通知展示计时与日程状态。闹钟独立注册到 AlarmManager，权限受限时仍保留普通提醒。
- 抽样检查固定用于学习任务；随时任务学习任务也会抽查。
- 提醒和计时页常驻通知需要保留。

## 构建与回归

构建：

```powershell
powershell -ExecutionPolicy Bypass -File .\build.ps1 -Clean
```

输出 APK 在 `dist/`，构建产物和本地密钥不会被提交。

用 JDK 17 在项目根目录检查时段合并、暂停计时与复盘上限。

```powershell
$src = 'src/com/luohaowen/dayflow'
& "$env:JAVA_HOME/bin/javac.exe" -encoding UTF-8 --release 8 -d build/tests "$src/Event.java" "$src/TimeUtils.java" "$src/StudyWindow.java" tests/StudyRulesTest.java
if ($LASTEXITCODE -eq 0) { & "$env:JAVA_HOME/bin/java.exe" -cp build/tests com.luohaowen.dayflow.StudyRulesTest }
```

每次修改后至少回归：

1. 四个主页面能打开，数据正常刷新。
2. 拖动时相邻页实时露出，松手吸附，底部导航固定。
3. 日程卡片左右滑、点击右侧占比、点击卡片中间。
4. 范围学习开始确认、数学题、计时、结束复盘。
5. 随时任务开始、返回、结束并加入日程。
6. 定时闹钟、后台抽查、夜间规划。
7. 回收站下拉和恢复。
8. 统计、设置和目标页面。
9. 日程和随时任务切换来源、取消与保存，核对来源和模板记录。
10. 开启或关闭后台常驻，分别检查锁屏、亮屏和全屏通知权限受限时的提醒。
11. 重叠学习任务分次结束后核对免打扰与待复盘记录。检查提前结束、暂停、空输入和超限输入。
12. 设置壁纸，滑动调节不透明度，检查四个主页、编辑、闹钟与复盘页。

## 固定修改流程

以后每次修改按同一顺序：

1. 重新读需求原话，对照现有界面。
2. 列出不符合、额外、缺失项和与主流应用的差异。
3. 先修改，再构建、安装。
4. 对相关功能录屏，录屏要包含真实交互。
5. 抽帧回看，检查页面、手势、数据库和回归项。
6. 继续改，改完重新录。
7. 交付 APK、问题清单、修复项、录屏和自查记录，不把未完成项说成完成。
