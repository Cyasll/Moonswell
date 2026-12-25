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

Moonswell runs on **Android 11 and later**. Download `moonswell-v1.0.3.apk` from the release page, check it against the published SHA-256, then open it on your phone.

Upgrading from 1.0.1? Copy any unsent text first, then install over the existing app. Standalone previews store their data separately.

1. Open **Keys** and tap **Add API Key**. Choose your provider, enter its API key, and save the card.
2. On the card, tap **Sync Models** and confirm the service address. You can also enter a model ID when editing the card.
3. Return to **Chat** and choose the card and model at the top. Try attaching a PDF and asking, “What are the three main points?”

For a compatible service, use the provider’s base URL for Chat Completions. For Responses, you can enter the full `/v1/responses` endpoint.

## What you can do

| New chat | Thinking & navigation | Phone Use preview | Settings |
| :---: | :---: | :---: | :---: |
| <a href="media/1.0.3/en-home.png"><img src="media/1.0.3/en-home.png" width="170" alt="New chat"></a> | <a href="media/1.0.3/en-navigation.png"><img src="media/1.0.3/en-navigation.png" width="170" alt="Thinking & navigation"></a> | <a href="media/1.0.3/en-phone.png"><img src="media/1.0.3/en-phone.png" width="170" alt="Phone Use preview"></a> | <a href="media/1.0.3/en-settings.png"><img src="media/1.0.3/en-settings.png" width="170" alt="Settings"></a> |

Captured from the signed 1.0.3 APK on a Pixel 9 Pro emulator. The Phone Use screen shows the built-in preview.

- **Pick up from an earlier message.** Long-press a message you sent to copy, select text, edit or recall it. Keep the original chat in a branch or replace later messages. Recalling a message restores the draft. Completed actions and charges still stand.
- **Organize chats.** Search message text, pin chats, group them in folders, or move several to the archive or Trash. Filter the sidebar by running tasks or pending approvals.
- **Set limits for longer tasks.** Adjust the number of rounds, time and spending limits, or turn off the round limit. Expand one summary per turn to see tool calls. Tap the context indicator to see usage inline.
- **Read files and find photos.** Attach images, PDFs, text or code. Replies can include tables, equations and interactive charts. With your permission, Moonswell can search photos by description and send candidate thumbnails to your model.
- **Use Phone Use across apps.** On Android 14 and later you can allow screen reading and actions in other apps. A soft glow along the screen edges indicates activity. Review requests in chat or in the floating capsule and tap **Stop** to take over. On Android 11–13, you handle steps in other apps.
- **Make the workspace yours.** Manage memory, instructions, skills and MCP tools in **Plugins**. Use `@` to pick them in chat. In **Settings → Appearance & layout**, choose from four styles each for the reasoning slider, pointer and Phone Use capsule. The app supports English, Simplified Chinese, Japanese and Korean.
- **Track usage.** Calls are recorded even when prices are missing. Sync prices to recalculate estimates for calls with usage data. Missing usage is flagged separately. Your provider issues the final bill.

[Seven-day chart](media/02-weather-7d.png) · [Photo search](media/03-gallery-search.png) · [18-second form demo](media/phone-use-form.mp4) · [Chinese captions](media/phone-use.zh-CN.vtt)

These examples use an earlier 1.0.x build on a Pixel 9 emulator with simulated replies, sample weather data and a generated photo.

PDFs can be up to 18 MiB. Moonswell renders up to the first four pages and sends the page images to a model with vision support. Text and code files can be up to 2 MiB, with the first 18,000 characters included in the request.

## Data and permissions

Chat requests go to the service you choose, which handles model availability and billing. In **Settings → Privacy and data**, you can see where data goes, stop a task and revoke access, manage Android permissions, and read third-party licenses. [Privacy and data details](PRIVACY.md#english)

### Chat permissions

New chats inherit the enabled tools in **Plugins → MCP tools → Moonswell Core**. Disabling a tool takes effect immediately. Refresh the list in an older chat to use newly enabled tools.

| Mode | When you are asked |
| --- | --- |
| On demand | Sensitive actions and actions with unclear risks |
| Strict review | Each risky action without an existing grant |
| Full access | Each time you enable it. Enabled tools then skip individual approvals. Android permissions and manual takeover still apply |

You can allow an action once, allow it for the chat, or deny it. Review existing chat permissions after upgrading.

You can turn off automatic GitHub release checks under **Settings → App updates**. Downloads and installation require confirmation.

## Build from source

The Android app uses Kotlin, Jetpack Compose, and the Gradle Wrapper. With JDK 17 and Android SDK 36 installed, run these commands from the repository root.

```sh
cd android-app
./gradlew testDebugUnitTest lintDebug assembleDebug
```

The debug APK is at `android-app/app/build/outputs/apk/debug/app-debug.apk`. Use a separate test device because debug and release share a package name by default. [Build and release](android-app/docs/android-release.md) · [Contributing](CONTRIBUTING.md) · [Security reporting](SECURITY.md) · [Changelog](CHANGELOG.md)

## What’s next

Android 1.0.3 connects directly to model services and MCP tools. The desktop MCP Bridge is planned for a later release, starting with macOS and an already signed-in Codex CLI. See the [roadmap](TODO.md#english).

## License and contact

The code is licensed under Apache-2.0. You can find contact details on the repository owner’s GitHub profile. [License](LICENSE) · [Brand guidelines](TRADEMARKS.md) · [Third-party notices](THIRD_PARTY_NOTICES.md)
