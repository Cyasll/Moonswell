# Security and privacy reports

To report a vulnerability privately, open **Security → Report a vulnerability** in this repository. If that form is unavailable, use the private contact details on the repository owner’s GitHub profile.

Include your Moonswell version, Android version or build, the feature involved, and steps to reproduce what you saw. Tell us what you expected to happen. If an example helps, keep it small and use test data in place of API keys, photos, screen contents, personal paths, or account details.

Security fixes go to the 1.0 release line. Please coordinate public disclosure privately with the maintainer so affected users have time to update. Feature requests and bugs that can be discussed publicly can go in Issues.

## Verify the Android release

Use the [official release page](https://github.com/Cyasll/Moonswell/releases) and compare the APK with `SHA256SUMS`. The application ID is `com.moonswell.app`. The 1.0.1 and 1.0.3 release APKs share the signing certificate shown below. Compare the certificate digest with a trusted previous installation as well as the file checksum for this release.

```sh
shasum -a 256 moonswell-v1.0.3.apk
apksigner verify --verbose --print-certs moonswell-v1.0.3.apk
```

**Signing certificate SHA-256**

`a260e5cc6dca9704fe47ad868f2423a897996596ff73af2f7d62dbb31a4f0192`

If verification fails, keep the installed app and its data. Stop the update and report the version, download source and observed digest privately. See [release verification](android-app/docs/android-release.md).

## 安全与隐私反馈

发现漏洞时，请打开仓库的 **Security → Report a vulnerability** 提交私密报告。也可以通过仓库所有者的 GitHub 个人资料私下联系维护者。

请附上 Moonswell 版本、Android 版本、涉及的功能、复现步骤，以及你预期和实际看到的结果。如果需要附示例，请用测试数据替代密钥、照片、屏幕内容、个人路径和账号信息。

安全修复面向 1.0 系列。请与维护者私下商定公开时间，给受影响的用户留出更新时间。功能建议和可以公开讨论的问题可发在 Issues。


## 核对 Android 发行包

从[官方发布页](https://github.com/Cyasll/Moonswell/releases)下载，按上方命令核对 APK 文件摘要和签名证书。文件 SHA-256 对应本版的 `SHA256SUMS`，证书 SHA-256 可与可信旧版核对。1.0.1 和 1.0.3 正式版的包名同为 `com.moonswell.app`，使用上方同一证书。若校验失败，请停止更新，保留现有应用和数据，私下反馈版本、下载来源和实际摘要。
