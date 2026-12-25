# Third-party notices

## Android app

Find license texts and credits in **Settings → Privacy and data → Third-party licenses**. The bundled notice lists the exact dependency coordinates, versions, and upstream notices. [Bundled notice](android-app/app/src/main/assets/third-party-notices.txt)

The 1.0.3 release dependency graph contains 139 distinct coordinates. Of these, 93 resolve to 94 binary artifacts and 46 are platforms, metadata or constraints. R8 removes unused code from the APK.

| Component | Terms and source |
| --- | --- |
| AndroidX, Jetpack Compose, Material, Navigation, Browser, and the Material icon vectors | Apache-2.0, except the DataStore component listed below. [AndroidX](https://github.com/androidx/androidx) · [Material icons](https://github.com/google/material-design-icons/blob/master/LICENSE) |
| AndroidX DataStore Preferences' relocated Protocol Buffers runtime | `androidx.datastore:datastore-preferences-external-protobuf:1.1.7` declares BSD-3-Clause. [Upstream license](https://github.com/protocolbuffers/protobuf/blob/v21.12/LICENSE) |
| Android NDK libc++ headers in the AndroidX DataStore native counter | Apache-2.0 with LLVM Exceptions. [NDK source notice](https://android.googlesource.com/toolchain/llvm-project/+/4c603efb0cca074e9238af8b4106c30add4418f6/libcxx/LICENSE.TXT) |
| Kotlin, JetBrains annotations, Kotlinx Coroutines and Serialization | Apache-2.0, with GWT and Guava attributions, ThreeTen backport code under BSD-3-Clause, and Boost-derived JVM math under BSL-1.0. [Kotlin component notices](https://github.com/JetBrains/kotlin/blob/v2.1.20/license/README.md) · [Coroutines notice](https://github.com/Kotlin/kotlinx.coroutines/blob/1.9.0/license/NOTICE.txt) · [Serialization notice](https://github.com/Kotlin/kotlinx.serialization/blob/v1.8.1/license/NOTICE.txt) |
| Guava ListenableFuture and JSpecify annotations | Apache-2.0. [Guava license](https://github.com/google/guava/blob/v26.0/COPYING) · [JSpecify](https://github.com/jspecify/jspecify) |
| ZXing Core 3.5.3 | Apache-2.0. [ZXing source and license](https://github.com/zxing/zxing/tree/zxing-3.5.3) |
| OkHttp 4.12.0 and Okio 3.6.0 | Apache-2.0. [OkHttp](https://github.com/square/okhttp/tree/parent-4.12.0) · [Okio license](https://github.com/square/okio/blob/parent-3.6.0/LICENSE.txt) |
| Mozilla Public Suffix List data embedded by OkHttp | MPL-2.0. The upstream source and the compressed table in the resolved OkHttp binary contain the same 9,507 rules. Both the source tree and the APK include the corresponding source file. [Source copy](android-app/app/src/main/assets/third-party/public_suffix_list.dat) · [OkHttp release source](https://github.com/square/okhttp/blob/parent-4.12.0/okhttp/src/test/resources/okhttp3/internal/publicsuffix/public_suffix_list.dat) · [MPL-2.0](https://www.mozilla.org/MPL/2.0/) |

## Repository and Python bridge

The Gradle 8.11.1 wrapper is part of the repository and includes its license in `META-INF/LICENSE` inside the JAR. The Android build downloads the Gradle distribution separately. [Gradle license](https://github.com/gradle/gradle/blob/v8.11.1/LICENSE)

The Python reference bridge runs separately from the Android app. It uses `websockets>=13` under BSD-3-Clause. The optional `mcp` extra installs the Model Context Protocol Python SDK, whose v1.2.0 release uses the MIT License. Each installed version comes with its own notices. Your package manager installs any Python development tools and their dependencies separately. [Bridge dependency declarations](mcp-bridge/pyproject.toml) · [websockets license](https://github.com/python-websockets/websockets/blob/main/LICENSE) · [MCP Python SDK license](https://github.com/modelcontextprotocol/python-sdk/blob/v1.2.0/LICENSE)

## Provider logos

Provider logos identify the services you can connect in Moonswell. The marks belong to their respective owners. [OpenAI Blossom](https://openai.com/brand/) · [Google AI Studio](https://aistudio.google.com/) · [Claude by Anthropic](https://claude.com/) · [DeepSeek](https://www.deepseek.com/)
