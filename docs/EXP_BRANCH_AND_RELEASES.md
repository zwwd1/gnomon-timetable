# 普通版实验功能、版本与发布

## 产品基线

`main` 是唯一持续维护的应用基线。原 `exp` 分支及 `-expN` 标签保留历史记录，暂不继续开发或发布独立实验版。厂商课程通知能力作为“实验功能”进入普通版，不建立第二套应用版本、更新通道或数据库。公开 GitHub 版启用，商店版关闭。

普通版继续保持相同的应用包名、Room 数据库、备份协议和发布签名。不能通过清库、换包名或换签名处理兼容问题。历史实验包可按 Android 版本号和签名规则覆盖安装普通包。

## 实验功能边界

- `feature/experimental/` 集中维护厂商模式选择、小米通知扩展与设置接入；`feature/coloros/` 和 `coloros-wakeup-proxy/` 维护 ColorOS/荣耀课程组件及协议。公共通知和设置代码只保留少量调用钩子。
- `BuildConfig.SLEEPDOWN_EXPERIMENTAL_FEATURES` 在 `github` 渠道为 `true`，在 `store` 渠道为 `false`。Shizuku 依赖、权限、Provider 与实现只进入 `app/src/github/`；商店渠道使用空桥接实现。ColorOS 课程导出 Provider 也只在 GitHub Manifest 注册。
- OPPO/一加/realme：普通通知、实时活动、流体云、流体云+实时活动。荣耀：普通通知、实时活动、YOYO建议+实时活动。小米/Redmi/POCO：普通通知、实时活动、超级岛。用户主动选择通知样式，系统专属配置说明按设备分别展示。
- 仅流体云模式关闭 SleepDown 自身课程实时活动；ColorOS 组合模式的课前提醒交由流体云，课中、课间及次日提醒继续使用实时活动。荣耀 YOYO 建议同时保留实时活动。组件只提供读取入口，不维护第二份课表；发现官方 WakeUp 课程表占用相同包名时提示冲突，不自动卸载或覆盖。
- 小米超级岛使用独立的高重要级别通道直接发送焦点通知；[小米官方模板 2](https://dev.mi.com/xiaomihyperos/documentation/detail?pId=2143) 的左右内容及息屏文字由用户选择，小岛显示应用图标，[展开态模板 9](https://dev.mi.com/xiaomihyperos/documentation/detail?pId=2142)显示课程详情、课前原生倒计时和“查看课表”按钮，展开光效可关闭。岛通知不经实时活动前台服务重发，课程开始和结束由既有闹钟更新。必须完成 Shizuku 或 root 授权才能发送超级岛；GitHub 版在发送前短暂调整小米服务联网规则，随后恢复，并记录中断状态供下次启动恢复。此能力影响系统服务，需要小米真机逐项验收。
- 商店版制作时可移除隔离目录、组件模块、GitHub Manifest 入口和公共调用钩子；不能直接删除当前已发布用户数据或迁移逻辑。

## 版本与更新

当前应用版本以 `app/build.gradle.kts` 中 `sleepDownVersionName` 和 `versionCode` 为准。正式版使用 `MAJOR.MINOR.PATCH`，普通 Beta 使用 `MAJOR.MINOR.PATCH_betaN`。不再从普通版生成 `-expN` 版本名或单独实验 APK。

GitHub 版和商店版共用 GitHub 官方更新源及应用内检查、下载与安装入口。公开版本先按数字版本号比较，同一数字版本按 `exp < alpha < beta < preview < rc < stable` 排序。同一 Release 若同时有主应用与课程组件，应用更新只选主应用 APK，文件名含 `coloros-course-component` 或 `wakeup-proxy` 的附件不能作为主应用安装。

`releases/update.json` 使用 GitHub Releases 数组结构。新增正式版时保留已有记录及 `tag_name`、`name`、`body`、`html_url`、`prerelease`、`assets[].name` 和 `assets[].browser_download_url` 字段，附件地址指向已核对的正式签名 APK。可选的 `mandatory: true` 要求旧版本升级，`minSupportedVersion` 可限定最低支持版本。后续可选版本仍承接历史最低要求。正常更新使用 `mandatory: false` 或省略该字段；只有发布明确的最低版本策略时才设置门槛。已发布的旧客户端仍按其原有规则使用版本标签和 APK 下载地址。

从 1.2.23 起，客户端默认在本进程联网确认较新的正式版后要求升级。`releases/remote-config.json` 的 `switches.forceUpdates` 可关闭这个默认策略，已声明的 `mandatory` 或最低版本仍生效。缓存的更新记录只用于状态与红点。

公开配置的 `schemaVersion` 为 `1`。`notices` 支持 `banner` 或 `dialog`、版本号与有效期，`recommendedAccent` 和 `accents` 接受 `#RRGGBB`。仅公开已获同意的赞赏昵称与记录。`supporterBadges` 是公开展示配置，不能用于授权。`presenceBaseUrl` 为独立 HTTPS 域名，留空时客户端停用在线心跳。客户端优先读取主线 GitHub Raw，失败时尝试 GitHub Contents API，并保留最后一次校验通过的配置。

| 字段 | 发布约定 |
| --- | --- |
| `switches` | `forceUpdates`、`iconAnimations`、`liveActivities`、`ai`、`fireworks` 和 `presence` 都是布尔值。`presence` 仍需用户在应用内主动开启。 |
| `notices` | 每项需要唯一 `id`、`title`、`content`、`severity`、`displayMode`、`startAt`，可填 `endAt`、`minVersionCode`、`maxVersionCode` 和 `enabled`。时间写 Unix 秒。 |
| `accents` | 每项填写 `name` 与 `rgb`。`recommendedAccent` 仅影响使用推荐色的用户。 |
| `donations` | 开启 `published` 后，客户端按 `supporterId` 汇总 `entries`。每条填写唯一 `id`、公开昵称 `supporterId`、人民币分 `amountCents`，可用 `enabled: false` 隐藏。 |
| `supporterBadges` | 每项填写 `code` 和 `title`，应用在本机匹配用户输入的徽章码。 |

应用前台联网时约每五分钟检查配置变更。维护者修改后可先校验 JSON，并用测试版确认公告范围和各功能开关。

课程组件单独使用 `com.suda.yzune.wakeupschedule` 包，当前构建版本为 `6.0.18` / `versionCode 258`，最低兼容版本仍为 `6.0.17` / `257`。应用内“安装课程组件”查找 Gitee Release 附件，下载后核对包名、签名和版本，再决定是否进入安装；组件接口或最低要求变化时，主应用与契约测试一并更新。公开发布主应用与组件时分别核对版本、证书和下载附件，不覆盖旧标签或旧附件。

## 验证与发布

普通 GitHub 版使用 `:app:assembleGithubRelease` 构建；需要验证商店隔离时使用 `:app:assembleStoreRelease`。厂商实验功能至少检查模式可见性、组件读取、通知、Shizuku 授权与恢复路径，以及两个渠道的合并 Manifest。构建和单元测试不能代替 OPPO、荣耀和小米设备上的通知与后台行为验收。

每次 Beta 发布按全局指南更新应用内日志和发布页，保留本轮各 Beta 的独立发布记录。正式版打包时归并本轮 Beta 内容，应用内发布历史仍会从 GitHub 补充公开的预发布记录。远端标签、Release 和附件须在用户授权范围内操作。历史 `exp` 分支及标签不重写、不强推。
