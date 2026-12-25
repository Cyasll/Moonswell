# Android 1.0.3 构建与更新验证

以下命令从 `android-app` 运行，使用 JDK 17、Android SDK 36、Build Tools 35.0.0。目标 API 35，最低 API 30。使用独立构建环境时，设置 `ANDROID_HOME` 和隔离的 `ANDROID_USER_HOME`，把 JDK 的 `bin` 目录放到 PATH。

## 本地检查

```sh
./gradlew --console=plain testDebugUnitTest lintDebug assembleDebug
python3 -B -m unittest discover -s tools -p 'test*.py'
python3 -B tools/update_fixtures.py
./gradlew --console=plain assembleDebugAndroidTest
```

第三步可选，用本次调试密钥和临时测试密钥生成四个只含清单的 APK，随测试包一起打包。这样可以在设备上验证更高版本、旧版本、其他包名和签名不一致四条路径。清理构建目录、更换调试密钥或修改版本号后应重新生成。工具不会发布或安装测试文件。没有样本时，设备用例只运行该路径的损坏包检查。提供样本时，测试还会按当前设备状态验证安装权限。未授权时必须中止，已授权时只检查安装意图、内容和只读标志，不启动安装器。

在专用测试设备上指定序列号并运行以下命令。若模拟器位于另一台宿主机，可把两个 APK 提供给宿主机上的独立 ADB。

```sh
adb -s "$ANDROID_SERIAL" install --no-streaming -r app/build/outputs/apk/debug/app-debug.apk
adb -s "$ANDROID_SERIAL" install --no-streaming -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb -s "$ANDROID_SERIAL" shell am instrument -w com.moonswell.app.test/androidx.test.runner.AndroidJUnitRunner
```

先关闭测试设备上 Moonswell 的无障碍服务，再运行 UI 自动化。工具接管无障碍连接会影响 Phone Use 的测试结果。跨应用操作使用离线测试应用单独验证。纯绘制测试验证所有内置组合，仍需观察目标机的挖孔、圆角、字体、系统通知和手势表现。

本次候选版的测试范围、模拟器结果、升级基线和未验证项见[1.0.3 验收记录](Moonswell-1.0.3-验收记录.md)。调试包与正式包共用包名。仅在独立测试环境使用调试包，已有数据的设备需先核对签名与版本。

## 早期独立体验包（内部测试记录）

12 月 25 日的界面体验版使用 `com.moonswell.app.preview103b`，中文桌面名称为「月涌 1.0.3 界面体验版」。12 月 23 日的体验版使用 `com.moonswell.app.preview103`。两者可以与已有的 1.0.2 共存，各自保存数据及授权。体验包的应用标识后缀只用于独立副本，仓库中的默认调试包仍使用原包名。不要为安装体验包而卸载旧版或清空会话。

- 仅在内部 UI 验收归档中提供以下并排构建脚本，公开源码包无需此步骤。在该内部归档的根目录运行 `python3 -B tools/parallel_build.py candidate-1.0.3/android-app preview-build`，再进入 `preview-build` 运行 `./gradlew --console=plain assembleDebug`。
- 每轮使用独立的临时调试密钥，验证结束后清理。即使版本号相同，新生成的密钥也无法覆盖之前的安装。后续独立测试轮次沿用新的应用标识，并在桌面名称和无障碍服务名称中标明版本。
- 用两份不同签名的包验证并排安装，分别保存并恢复一条草稿，核对应用 UID、旧版会话、附件及用量记录。另在隔离设备上用同一临时测试签名重建旧版和新版，验证覆盖升级。

## 1.0.3 发布前检查

- 上一公开版为 GitHub `v1.0.1`（APK 内部名 `1.0.1-brand`，19）。1.0.2 的改动合并到 `v1.0.3`（21）。旧版输入框未持久化，升级前请复制未发送的重要文字。
- 核对目标提交包含完整 Android 改动、新文件、许可声明和文档。源码归档应与提交逐文件一致，排除本机配置、签名材料、缓存和测试产物。确认版本标签和源码来自同一提交。
- Android 正式版仅交付手机端功能，保持 `COMPUTER_PREVIEW=false`，不声明 Bridge 协议版本。macOS 与 Codex 见 [TODO](../../TODO.md)。
- 同一稳定版发布记录应包含下表的四个附件。先完成附件上传和校验，再将版本标为最新稳定版。草稿与预发布版不用于更新分发。

| 附件 | 用途 |
| --- | --- |
| `moonswell-v1.0.3.apk` | 正式签名的独立安装包 |
| `moonswell-android.json` | 同一个安装包的名称、字节数、SHA-256、版本和应用内说明 |
| `moonswell-v1.0.3-source.zip` | 含 Gradle Wrapper、源码、许可与文档的版本快照 |
| `SHA256SUMS` | 上述三个文件的 SHA-256，使用 `shasum -a 256 -c SHA256SUMS` 核对 |

## 发布包

- 包名保持 `com.moonswell.app`，本版 `versionName=1.0.3`，`versionCode=21`。发布前核对各分发渠道实际已发版本号及签名。调试构建可连接模拟电脑端，正式构建关闭此预览。详见[连接协议](computer-link-v1.md)。
- `./gradlew --console=plain assembleRelease` 在未提供签名配置时生成未签名包。正式发布构建从受保护的环境读取 `MOONSWELL_SIGNING_STORE_FILE`、`MOONSWELL_SIGNING_STORE_PASSWORD`、`MOONSWELL_SIGNING_KEY_ALIAS` 和 `MOONSWELL_SIGNING_KEY_PASSWORD`。不要把密钥或变量值写入仓库、构建记录或发布说明。
- 先验证正式签名、包对齐和从上一版覆盖升级，再为最终命名、已签名的独立 APK 生成元数据。签名或重命名后须重新生成。脚本不持有发行证书指纹，最终发行身份仍需与上一版核对。可参考 [Android 应用签名和密钥升级](https://developer.android.com/studio/publish/app-signing)。

```sh
"$ANDROID_HOME/build-tools/35.0.0/zipalign" -c -P 16 4 "$SIGNED_APK"
"$ANDROID_HOME/build-tools/35.0.0/apksigner" verify --verbose --print-certs "$SIGNED_APK"
python3 -B tools/release_metadata.py "$SIGNED_APK"
```

正式包应使用原发行身份，证书指纹见[签名核验](../../SECURITY.md)。脚本在 APK 旁生成 `moonswell-android.json`。可选 `--notes` 指向不超过 4,000 个字符的 UTF-8 说明文件。只有正式启用并验证了电脑协议的版本才使用 `--bridge-protocol`。不要用调试包、测试包、未签名包或拆分包作为更新源。

## 应用如何发现更新

把元数据和对应的 APK 放在 Cyasll/Moonswell 同一条稳定版 Release。客户端从 [GitHub 的 latest release 接口](https://docs.github.com/en/rest/releases/releases#get-the-latest-release) 获取资源 ID，只使用同一条发布记录中的上传文件。元数据不携带下载 URL。旧标签缺少元数据时只能查看 Release 页面。1.0.1 用户需从发布页手动完成这次升级。APK 最大 512 MiB，元数据最大 64 KiB。

`schema=1` 要求 `packageName, versionCode, versionName, apk, size, sha256`。版本比较只看整数 versionCode。自动检查在正式版默认开启，调试版默认关闭。完成欢迎流程后在应用可见期间检查，成功后间隔 24 小时，失败时延后重试。用户可在设置中手动检查、稍后提醒或忽略当前版本。

用户主动下载后，手机检查文件大小、SHA-256、包名、版本、最低系统和签名身份，再通过受限的只读 URI 交给系统安装器。没有对应安装权限时可以打开正式发布页。安装确认仍由用户完成。下载中断或任何校验失败时不要让用户卸载现有应用。若已公开的版本存在问题，先撤下错误更新，再用更高版本号提供修复包。

升级前保留原有本地副本和密钥。若迁移发生异常，先检查旧数据能否解密和恢复，避免清除应用数据。补录价格只重算派生费用，不能重放工具操作、清空预算或重复导入旧用量。
