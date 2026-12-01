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

Moonswell 适用于 **Android 11 及以上**。从发布页下载 APK，核对页面提供的 SHA-256 校验值，然后在手机上打开安装。

1. 打开「密钥」，点「添加密钥」。选择服务商，填入它签发的 API Key 后保存。新卡默认选中 OpenAI。
2. 在密钥卡上点「同步模型」并确认服务地址。你也可以在编辑密钥时手动填入模型 ID。
3. 回到「对话」，从顶部选好密钥卡和模型。试着附上一份 PDF，问「这份资料的三个要点是什么？」

连接兼容服务时，Chat Completions 使用服务商提供的基础地址，Responses 可填写完整的 `/v1/responses` 地址。

## 看看它能做什么

| 新建对话 | 七日气温图 | 相册搜索 | 思考等级 |
| :---: | :---: | :---: | :---: |
| <a href="media/01-home-gpt.png"><img src="media/01-home-gpt.png" width="165" alt="选择 GPT 后的新建对话页"></a> | <a href="media/02-weather-7d.png"><img src="media/02-weather-7d.png" width="165" alt="对话中的七日气温折线图"></a> | <a href="media/03-gallery-search.png"><img src="media/03-gallery-search.png" width="165" alt="可打开原图的相册搜索结果"></a> | <a href="media/04-thinking.png"><img src="media/04-thinking.png" width="165" alt="用月相滑块调节思考等级"></a> |

- **按对话选模型。** 每个会话都可以选模型、设置工具权限，再拖动月相滑块调节当前模型支持的思考等级。滑块遵循系统的减少动态效果设置。
- **在聊天里读文件、看图表。** 直接附上图片、PDF、文本或代码，让模型帮你梳理资料。回复可以呈现 Markdown、表格、公式和可点按的原生图表。
- **用一句话找照片。** 试试问「上个月去海边的照片在哪？」授权后，Moonswell 会搜索手机里的照片，并在聊天里给出可打开原图的结果。模型可查看候选照片的缩略图。
- **让 Phone Use 帮你操作手机。** 在 Android 14 及以上，你可以授权 Moonswell 在其他应用中读屏或填写表单。会话选用「全自动」后，常规操作可以连续执行。需要自己接手时，点悬浮的「停止」即可。Android 11–13 上涉及其他应用窗口的步骤由你手动完成。
- **按自己的习惯配置。** 在「插件」里管理记忆、指令、技能和 MCP 工具，用 `@` 指定本次要用的能力。你也可以按模型或密钥卡查看用量和预估费用，并自定义主题和图标。界面支持简体中文、英语、日语和韩语。

演示在 Pixel 9 模拟器上录制，使用模拟模型回复、示例天气数据和生成的样片。视频里，Phone Use 经逐次确认，在行程表单中填入「海边散步」并保存。 [观看 18 秒演示](media/phone-use-form.mp4) · [中文字幕](media/phone-use.zh-CN.vtt)

单个 PDF 最大 18 MiB。Moonswell 最多发送前四页的渲染图，需要选择支持视觉的模型。文本和代码文件最大 2 MiB，请求包含正文的前 18,000 个字符。

## 数据与授权

聊天请求会发给你选定的服务，模型可用性和收费由该服务决定。打开「设置 → 隐私与数据」，可以查看数据去向、停止任务并撤回授权、管理 Android 权限，或查阅第三方许可。 [隐私与数据说明](PRIVACY.md)

## 从源码构建

Android 工程使用 Kotlin、Jetpack Compose 和 Gradle Wrapper。安装 JDK 17 与 Android SDK 36 后，从仓库根目录运行以下命令。

```sh
cd android-app
./gradlew testDebugUnitTest lintDebug assembleDebug
```

调试 APK 位于 `android-app/app/build/outputs/apk/debug/app-debug.apk`。仓库也提供 Python 参考桥接和通信协议。App 内的 ACP 集成目前为预览功能。 [桥接协议](protocol/spec.md) · [贡献指南](CONTRIBUTING.md) · [安全反馈](SECURITY.md) · [版本记录](CHANGELOG.md)

## 后续计划

- **1.0.x** 会重点关注安装与升级体验，增加更多 Android 版本和设备上的隐私测试，并改善高思考等级的动画流畅度。
- **1.1** 计划探索由你保管密钥的加密导出与恢复，以及更细的第三方插件权限。

## 许可与联系

代码采用 Apache-2.0。项目联系信息见仓库所有者的 GitHub 个人资料。 [许可证](LICENSE) · [品牌使用](TRADEMARKS.md) · [第三方声明](THIRD_PARTY_NOTICES.md)
