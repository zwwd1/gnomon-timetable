<div align="center">
<img src="app/src/main/res/drawable-nodpi/campus_icon_portrait.webp" width="88" alt="Gnomon 图标">
<h1>Gnomon 课程表</h1>
<p>下节课在哪儿？今天还有几节课？打开手机就能看，没网也能查已经存好的课表。</p>

**[第一次用](docs/SCVTC_USAGE.md) · [遇到问题](#faq) · [提交反馈](https://github.com/zwwd1/gnomon-timetable/issues) · [开发进度](docs/SCVTC_USAGE.md#progress)**
</div>

<a id="download"></a>

## 从哪里开始

- **设置顶部有「四川职业技术学院」** → [连接学校](docs/SCVTC_USAGE.md#current)。在学校页面完成认证，回来核对学期和上课时间。只想看课表，也可以直接从文件导入。
- **底栏有「个人中心」** → [旧版使用指南](docs/SCVTC_USAGE.md#classic)。在「自动刷新课表」里查看上次成功时间，管理教务连接。
- **准备换手机或换版本** → 在旧手机做完整备份，再导出一份 ICS。先核对新手机上的课程、周次和作息，再处理旧应用。ICS 只带课程信息，不会迁移登录状态。

> 本仓库保留 [1.x 历史发行](https://github.com/zwwd1/gnomon-timetable/releases) 和 [1.2.23 源码](https://github.com/zwwd1/gnomon-timetable/tree/bb278c4dd728e1d68ae978e2562b21a4ecd3b780)。采用 [NexioSchedule](https://github.com/HaoZai000/NexioSchedule) 框架的重构版与 1.x 包名不同，可并存。这里没有发布新版安装包。

由 **zwwd1** 维护，与学校无隶属关系。1.x 基于 **xiaomanjun233** 的 [SleepDown 课程表](https://github.com/xiaomanjun233/SleepDown-Schedule)，适用[原项目许可](LICENSE.md)。[开发文档](#docs) · [来源与许可](#credits)

---

<a id="screenshots"></a>

## 1.x 界面预览

<table><tr>
<td align="center"><img src="docs/images/20261017/timetable.png" width="240" alt="Gnomon 实机周课表"><br><b>周课表</b><br>点按查看详情，长按编辑课程。</td>
<td align="center"><img src="docs/images/20261017/profile.png" width="240" alt="Gnomon 实机个人中心"><br><b>个人中心</b><br>设置、更新、导入和导出。</td>
<td align="center"><img src="docs/images/20261017/motion.png" width="240" alt="Gnomon 实机材质与动效设置"><br><b>材质设置</b><br>调整材质质量和入场动画。</td>
</tr></table>

配图拍摄于 **2026-10-17，Redmi K40 / Android 13，Gnomon 1.2.14**。画面来自实际应用，操作说明见[图文上手](docs/SCVTC_USAGE.md)。

---

<a id="features"></a>

## 1.x 功能总览

| 课程安排 | 教务与离线数据 | 外观与工具 |
| :--- | :--- | :--- |
| 日 / 周课表、教师与教室 | 川职认证与课表同步 | 液态 / 高斯 / 柔光材质 |
| 点按查看、长按编辑 | 成绩、学期与学分查询 | 完整 / 均衡 / 低负载质量 |
| 多课表、作息与课程提醒 | 已保存课表离线查看 | 入场动画与系统动画状态 |
| 桌面组件与今日课程 | 按账号、学期保存记录 | JSON / ICS、本机备份及手动 WebDAV |

课程详情、编辑、作息和提醒围绕原生课表展开。同步失败时保留上次成功保存的课程。具体入口见[图文上手](docs/SCVTC_USAGE.md)和[功能范围](docs/GNOMON_1.2.14.md)。

---

<a id="start"></a>

## 开始使用

1. 登录后核对课表名称、学期起始日和本周课程。学校要求验证码时，请本人在学校页面完成。
2. 查看节次时间，普通教学和实训可能采用不同作息。确认后再开课前提醒。
3. 需要换机或修改大量课程时，先做完整备份。分享课程可另存 ICS，请注意文件里的教师和教室信息。

<a id="privacy"></a>

## 1.x 数据与隐私

学校登录和教务查询直接连接学校服务。密码和可恢复会话加密保存在手机里，普通课表导出不包含学校凭据。课程和作息存放在应用私有数据库中。普通课程记录没有做逐字段加密。

上游云同步和匿名统计目前暂停。AI 和手动 WebDAV 需要自行配置，使用时会连接相应服务。导出的课表可能包含教师、教室和课程安排，分享前请自行检查。具体保存方式见[隐私说明](docs/SCVTC_PRIVACY.md)。

---

<a id="build"></a>

## 构建本仓库的 1.x

Kotlin / Compose 承载界面、编辑与提醒，Room 保存课程和配置。川职认证和查询位于 `cn/scvtc/campus`，课程校验规则在 `school-core`。会话优先复用，需要时尝试重新认证。读取失败保留上次课表，写入前分别校验账号与学期。

![从学校认证、校验到本机保存与页面展示的数据流程](docs/images/project-data-flow.svg)

### 自行构建

准备 **JDK 21、Android SDK 37**，配置 `JAVA_HOME` 与 `ANDROID_HOME`，使用仓库的 Gradle Wrapper：

```powershell
git clone https://github.com/zwwd1/gnomon-timetable.git
cd gnomon-timetable
.\gradlew.bat :app:assembleGithubRelease
```

构建沿用仓库的 Gradle Wrapper，以及项目附带的 Miuix / Backdrop 补丁来源。发布签名配置放在仓库外。完整工具链和签名变量见[构建与实现](docs/SCVTC_ARCHITECTURE.md)。

要复现 1.2.23，请查看[发行对应源码](https://github.com/zwwd1/gnomon-timetable/tree/bb278c4dd728e1d68ae978e2562b21a4ecd3b780)。自行签名不等于原签名覆盖升级。

---

<a id="maintenance"></a>

## 反馈问题

[查看已有问题或新建反馈](https://github.com/zwwd1/gnomon-timetable/issues)。请附上版本号、手机型号、系统版本、复现步骤和预期结果。截图请遮住姓名、学号、成绩和验证码，切勿上传密码、登录链接、Cookie、完整备份或签名文件。[查看历史验证范围和已知失败](VERIFICATION.md)。

<a id="faq"></a>

## 常见问题

| 问题 | 优先检查 |
| --- | --- |
| 明明导入了，为什么本周空白？ | 看是否选中了学校课表，再核对开学日期、教学周和单双周。某周无课和整学期未导入是两种情况。 |
| 总要登录怎么办？ | 先看上次同步结果。网络异常时保留本机记录，密码变更或校方要求本人确认时重新认证。 |
| 提醒或同步延迟？ | 核对通知权限和系统省电设置。两个版本的自动同步触发方式见[使用指南](docs/SCVTC_USAGE.md)。 |

<a id="docs"></a>

## 文档

[打开文档目录](docs/README.md)：使用说明、隐私、开发和历史记录分开查阅。

| 想了解什么 | 阅读入口 |
| :--- | :--- |
| 登录、课程操作和故障处理 | [图文上手](docs/SCVTC_USAGE.md) |
| 作息、材质、文件和入口范围 | [1.2.14 功能说明](docs/GNOMON_1.2.14.md) · [作息设置](docs/PERIOD_SCHEMES_GUIDE.md) |
| 历史变更 | [1.2.23 更新说明](release-notes/v1.2.23.md) · [全部发行记录](https://github.com/zwwd1/gnomon-timetable/releases) |
| 认证、数据流程与构建 | [构建原理](docs/SCVTC_ARCHITECTURE.md) · [开发文档目录](docs/README.md) |
| 数据保存与实际验证 | [隐私说明](docs/SCVTC_PRIVACY.md) · [验证记录](VERIFICATION.md) |
| 项目来源与许可 | [原项目介绍](docs/UPSTREAM_README.md) · [许可证](LICENSE.md) · [第三方说明](THIRD_PARTY_NOTICES.md) |

---

<a id="credits"></a>

## 来源与许可

本项目基于 [SleepDown课程表](https://github.com/xiaomanjun233/SleepDown-Schedule) 修改，原作者 **xiaomanjun233**。川职适配由 **zwwd1** 维护。原许可、版权和第三方说明完整保留：[LICENSE.md](LICENSE.md) · [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。界面组件感谢 Miuix 与 AndroidLiquidGlass。
