# Contributing to Moonswell

Open a focused pull request and tell us what changes for users and how you checked it. Start the title with `fix`, `feat`, `docs`, or `test`. For UI changes, include before-and-after screenshots with sample data. If you change a permission, explain what data is shared, who receives it, and what happens when someone declines or revokes access.

Code contributions use Apache-2.0. Sign off each commit with `git commit -s` using an identity you have the right to use. Your sign-off certifies that your contribution meets the Developer Certificate of Origin. Keep applicable notices for imported code and assets. [Developer Certificate of Origin 1.1](https://developercertificate.org/) · [Brand guidelines](TRADEMARKS.md)

## Build and verify

Use Linux with JDK 17, Android SDK 36, and Python 3.11 or later. The Android app targets API 35 and runs on API 30 and later. Release verification uses a Pixel 9 Pro emulator on Android 15 or later. Run each command block from the repository root.

### Android app

```sh
cd android-app
./gradlew testDebugUnitTest lintDebug assembleRelease
python3 -B -m unittest discover -s tools -p 'test*.py'
```

Without signing configured, `assembleRelease` produces an unsigned APK. Use `./gradlew assembleDebug` from `android-app` for a build you can install locally. Pull request workflows build and test the app. The maintainer manages signing keys for official releases separately.

See [Android release checks](android-app/docs/android-release.md) for device tests, signing and update metadata. When changing dependencies, review the resolved release classpath, [bundled credits](android-app/app/src/main/assets/third-party-notices.txt) and [third-party notices](THIRD_PARTY_NOTICES.md).

### Python reference bridge

The existing Python project is a separate reference implementation. Android 1.0.3 disables computer pairing in release builds. Track the planned macOS and Codex integration in the [roadmap](TODO.md#english).

```sh
cd mcp-bridge
python -m venv .venv
.venv/bin/python -m pip install -e '.[dev]'
.venv/bin/python -m pytest -q
```

Use mock model endpoints and test keys. For bug reports, include the steps to reproduce the issue and the Android version. [Report a security or privacy issue](SECURITY.md)

## Android UI and translations

Use Material 3 color tokens and check dark mode, reduced motion, text scaling, and accessible controls. Update English, Simplified Chinese, Japanese, and Korean resources together. Keep format arguments such as `%1$s`. For a new language, update `locales_config.xml`, language preferences, and the locale parity tests too.

Review any new lint findings. Add a regression test when you change privacy or how data is saved.

## 中文贡献说明

每个 PR 聚焦一个改动，说明它对用户有什么影响，以及你是怎么验证的。界面改动请附上使用示例数据的前后截图。调整权限时，写明会共享什么、发给谁，以及拒绝或撤回后的行为。

代码贡献采用 Apache-2.0，请用 `git commit -s` 签署 DCO。Android 和 Python 参考实现可按上方命令分别验证。调整依赖时请同步核对应用内和仓库的第三方声明。正式版关闭电脑配对入口，MCP Bridge 后续计划见 [TODO](TODO.md)。 [安全与隐私反馈](SECURITY.md)
