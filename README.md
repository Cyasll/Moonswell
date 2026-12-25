<p align="center">
  <img src="android-app/app/src/main/res/mipmap-xxxhdpi/ic_moonswell_app.png" width="112" height="112" alt="Moonswell（月涌）App 图标">
</p>

<h1 align="center">Moonswell</h1>

<p align="center">
  <strong>在一个 Android 工作区里使用你熟悉的 AI 模型。</strong><br>
  用自己的 API Key 连接 OpenAI、Google AI Studio、Anthropic、DeepSeek 或兼容服务，在对话里读 PDF、画图表、找照片。需要填写表单时，也可以让 Phone Use 帮你操作。
</p>

<p align="center">
  <a href="https://github.com/Cyasll/Moonswell/releases/latest"><strong>下载 Android 版</strong></a> ·
  <a href="README.en.md">English</a> ·
  <a href="PRIVACY.md">隐私与数据</a>
</p>

## 开始使用

Moonswell 适用于 **Android 11 及以上**。从发布页下载 `moonswell-v1.0.3.apk`，核对页面提供的 SHA-256 校验值，然后在手机上打开安装。

从 1.0.1 升级时，先复制输入框里尚未发送的重要文字，再直接覆盖安装。独立体验版的数据保留在原应用中。

1. 打开「密钥」，点「添加密钥」。选择服务商，填入它签发的 API Key 后保存。
2. 在密钥卡上点「同步模型」并确认服务地址。你也可以在编辑密钥时手动填入模型 ID。
3. 回到「对话」，从顶部选好密钥卡和模型。试着附上一份 PDF，问「这份资料的三个要点是什么？」

连接兼容服务时，Chat Completions 使用服务商提供的基础地址，Responses 可填写完整的 `/v1/responses` 地址。

## 看看它能做什么

| 新对话 | 思考与导航 | Phone Use 预览 | 设置 |
| :---: | :---: | :---: | :---: |
| <a href="media/1.0.3/zh-home.png"><img src="media/1.0.3/zh-home.png" width="170" alt="新对话"></a> | <a href="media/1.0.3/zh-navigation.png"><img src="media/1.0.3/zh-navigation.png" width="170" alt="思考与导航"></a> | <a href="media/1.0.3/zh-phone.png"><img src="media/1.0.3/zh-phone.png" width="170" alt="Phone Use 预览"></a> | <a href="media/1.0.3/zh-settings.png"><img src="media/1.0.3/zh-settings.png" width="170" alt="设置"></a> |

1.0.3 正式签名包，截自 Pixel 9 Pro 模拟器。Phone Use 图片来自应用内预览。

- **在原消息上继续。** 长按自己发的消息可以复制、选择文字、修改或撤回。改动较早的消息时，可以保留原对话并另开分支，也可以覆盖后文。撤回会把输入放回草稿，已经执行的操作和产生的费用仍然有效。
- **整理会话。** 侧栏可按正文搜索，用文件夹和置顶整理对话，或批量归档、移入回收站。找正在运行或等待授权的任务时，可以直接按状态筛选。
- **控制每次任务。** 在「思考与执行 → 执行设置」调整轮次、时间和预算，也可以关闭轮次上限。每轮工具调用折叠成一条记录，点开看明细。点按上下文用量即可原地展开。
- **读文件、看图表、找照片。** 附上图片、PDF、文本或代码，回复可以包含表格、公式和交互图表。授权后还可以按描述查找相册里的照片，候选缩略图可能发送给模型。
- **让 Phone Use 帮你操作。** Android 14 及以上可授权读屏和操作其他应用。执行时，屏幕边缘有向内渐隐的彩色呼吸光。需要审批时，在对话或顶部胶囊里处理，点「停止」即可接手。Android 11–13 上涉及其他应用窗口的步骤由你完成。
- **按自己的习惯配置。** 在「插件」管理记忆、指令、技能和 MCP 工具，可用 `@` 在对话里选择。进入「设置 → 外观与布局」，思考滑条、Phone Use 光标和顶部胶囊各有四款样式，可分别搭配。支持简体中文、英语、日语和韩语。
- **查用量与费用。** 即使缺少价格也会记录调用。同步定价后，统计页按已有用量重算预估费用，缺少计量的调用会单独标明。实际费用以服务商账单为准。

[七日气温图](media/02-weather-7d.png) · [相册搜索](media/03-gallery-search.png) · [18 秒表单演示](media/phone-use-form.mp4) · [中文字幕](media/phone-use.zh-CN.vtt)

这些示例取自较早的 1.0.x 版本，在 Pixel 9 模拟器上使用模拟回复、示例天气和生成的样片。

单个 PDF 最大 18 MiB。Moonswell 最多发送前四页的渲染图，需要选择支持视觉的模型。文本和代码文件最大 2 MiB，请求包含正文的前 18,000 个字符。

## 数据与授权

聊天请求会发给你选定的服务，模型可用性和收费由该服务决定。打开「设置 → 隐私与数据」，可以查看数据去向、停止任务并撤回授权、管理 Android 权限，或查阅第三方许可。 [隐私与数据说明](PRIVACY.md)

### 会话权限

新会话继承「插件与记忆 → MCP 工具 → Moonswell Core」中允许的工具。关闭某个工具立即生效，旧会话要使用新允许的工具时，请先刷新清单。

| 模式 | 何时询问 |
| --- | --- |
| 按需执行 | 操作敏感或风险不明确时 |
| 严格审核 | 逐项审核尚未授权的风险操作 |
| 完全访问 | 每次开启都需要确认，之后可用工具跳过逐项审批。系统权限和人工接管要求仍然有效 |

收到审批请求时可选「本次允许」「本对话允许」或「拒绝」。升级后请检查旧会话的权限。

可以在「设置 → 应用更新」关闭 GitHub 稳定版自动检查，下载和安装均需你确认。

## 从源码构建

Android 工程使用 Kotlin、Jetpack Compose 和 Gradle Wrapper。安装 JDK 17 与 Android SDK 36 后，从仓库根目录运行以下命令。

```sh
cd android-app
./gradlew testDebugUnitTest lintDebug assembleDebug
```

调试 APK 位于 `android-app/app/build/outputs/apk/debug/app-debug.apk`。调试版和正式版默认包名相同，请使用独立测试设备。 [构建与发布](android-app/docs/android-release.md) · [贡献指南](CONTRIBUTING.md) · [安全反馈](SECURITY.md) · [版本记录](CHANGELOG.md)

## 后续计划

1.0.3 先专注 Android 本地体验。手机可直接连接模型和 MCP 工具。电脑 MCP Bridge 计划从 macOS 和 Codex 开始，复用电脑上已登录的 CLI，正式版尚未开放该入口。进度和其他计划见 [TODO](TODO.md)。

## 许可与联系

代码采用 Apache-2.0。项目联系信息见仓库所有者的 GitHub 个人资料。 [许可证](LICENSE) · [品牌使用](TRADEMARKS.md) · [第三方声明](THIRD_PARTY_NOTICES.md)
