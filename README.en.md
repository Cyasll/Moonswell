<p align="center">
  <img src="android-app/app/src/main/res/mipmap-xxxhdpi/ic_moonswell_app.png" width="112" height="112" alt="Moonswell app icon">
</p>

<h1 align="center">Moonswell</h1>

<p align="center">
  <strong>Use your favorite AI models in one Android workspace.</strong><br>
  Bring your own API key for OpenAI, Google AI Studio, Anthropic, DeepSeek, or a compatible service. Read a PDF, turn data into a chart, find a photo, or let Phone Use fill in a form in another app.
</p>

<p align="center">
  <a href="https://github.com/Cyasll/Moonswell/releases/latest"><strong>Download for Android</strong></a> ·
  <a href="README.md">简体中文</a> ·
  <a href="PRIVACY.md#english">Privacy and data</a>
</p>

## Get started

Moonswell runs on **Android 11 and later**. Download the APK from the release page, check it against the published SHA-256, then open it on your phone.

1. Open **Keys** and tap **Add API Key**. Choose your provider, enter its API key, and save the card. New cards start with OpenAI selected.
2. On the card, tap **Sync Models** and confirm the service address. You can also enter a model ID when editing the card.
3. Return to **Chat** and choose the card and model at the top. Try attaching a PDF and asking, “What are the three main points?”

For a compatible service, use the provider’s base URL for Chat Completions. For Responses, you can enter the full `/v1/responses` endpoint.

## What you can do

| New chat | Seven-day temperature chart | Photo search | Reasoning level |
| :---: | :---: | :---: | :---: |
| <a href="media/01-home-gpt.png"><img src="media/01-home-gpt.png" width="165" alt="New chat with a GPT model selected"></a> | <a href="media/02-weather-7d.png"><img src="media/02-weather-7d.png" width="165" alt="Seven-day temperature chart in a chat"></a> | <a href="media/03-gallery-search.png"><img src="media/03-gallery-search.png" width="165" alt="Photo search results that open the original photo"></a> | <a href="media/04-thinking.png"><img src="media/04-thinking.png" width="165" alt="Moon-phase slider for choosing a reasoning level"></a> |

- **Choose a model for each chat.** Pick a model and tool permissions for each conversation. Drag the moon-phase slider to choose a reasoning level available for that model. The slider respects your system’s reduced motion setting.
- **Read files and explore charts in chat.** Attach images, PDFs, text, or code and ask your model to go through them with you. Replies can include Markdown, tables, equations, and interactive native charts.
- **Find a photo by describing it.** Try asking, “Where are those beach photos from last month?” With your permission, Moonswell searches photos on your phone and shows results you can tap to open. Your model can view candidate thumbnails to identify a match.
- **Let Phone Use handle a few taps.** On Android 14 and later, you can let Moonswell read the screen or fill in a form in another app. Choose **Turbo** in the chat permissions to run routine actions automatically. Tap the floating **Stop** button whenever you want to take over. On Android 11–13, you handle steps that need access to another app’s window.
- **Set up your own workspace.** Manage memory, instructions, skills, and MCP tools in **Plugins**, then use `@` to pick what you need in a chat. Review usage and estimated cost by model or key card, and choose your own theme and icon. The interface is available in English, Simplified Chinese, Japanese, and Korean.

The screenshots and video were captured on a Pixel 9 emulator with simulated model replies, sample weather data, and a generated photo. In the video, you can follow each approval as Phone Use fills in and saves a short trip note. [Watch the 18-second demo](media/phone-use-form.mp4) · [Chinese captions](media/phone-use.zh-CN.vtt)

PDFs can be up to 18 MiB. Moonswell renders up to the first four pages and sends the page images to a model with vision support. Text and code files can be up to 2 MiB, with the first 18,000 characters included in the request.

## Data and permissions

Chat requests go to the service you choose, which handles model availability and billing. In **Settings → Privacy and data**, you can see where data goes, stop a task and revoke access, manage Android permissions, and read third-party licenses. [Privacy and data details](PRIVACY.md#english)

## Build from source

The Android app uses Kotlin, Jetpack Compose, and the Gradle Wrapper. With JDK 17 and Android SDK 36 installed, run these commands from the repository root.

```sh
cd android-app
./gradlew testDebugUnitTest lintDebug assembleDebug
```

Find the debug APK at `android-app/app/build/outputs/apk/debug/app-debug.apk`. The repository also includes a Python reference bridge and its protocol. ACP integration in the app is available as a preview. [Bridge protocol](protocol/spec.md) · [Contributing](CONTRIBUTING.md) · [Security reporting](SECURITY.md) · [Changelog](CHANGELOG.md)

## What’s next

- **1.0.x** focuses on installation and upgrades, privacy testing across more Android versions and devices, and smoother animation at higher reasoning levels.
- **1.1** plans include exploring encrypted export and restore with keys you hold, and more precise permissions for third-party plugins.

## License and contact

The code is licensed under Apache-2.0. You can find contact details on the repository owner’s GitHub profile. [License](LICENSE) · [Brand guidelines](TRADEMARKS.md) · [Third-party notices](THIRD_PARTY_NOTICES.md)
