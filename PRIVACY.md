# Moonswell 隐私与数据

适用于 Moonswell 1.0.3 Android 版。会话、导入的文件和记忆保存在手机上。发送消息时，Moonswell 把请求发给你选定的模型服务。你可以在「设置 → 隐私与数据」查看数据用途和管理授权。 [English](#english)

## 管理授权和数据

- **停止任务并撤回授权。** 在「设置 → 隐私与数据」点「停止并撤回」，确认后会停止当前任务，撤回所有对话的模型服务与工具授权，「完全访问」回到「严格审核」。已发送的数据和 Android 系统权限不受影响。请在系统设置中管理照片、通知和无障碍服务。
- **管理密钥和插件。** 在「密钥」更换或移除密钥卡，在「插件」管理记忆、技能和 MCP 连接。如果要让旧密钥失效，请在签发它的服务商处撤销。
- **删除会话或清除本机数据。** 会话移入回收站后仍可恢复，永久删除前请核对关联分支和子任务。撤回消息可留下草稿或原分支，已发生的外部操作和费用不会撤销。如需清除本机的聊天、导入文件、设置和凭据，请打开 Android 的「设置 → 应用 → Moonswell → 存储 → 清除存储」。从系统文件选择器选取的原始文件仍由原来的存储位置管理。
- **管理已经发送的数据。** 模型、搜索和插件服务各自管理收到的数据。如需查询保存期限或删除服务端的副本，请联系对应的服务商。

### 工具与会话权限

新会话继承「插件与记忆 → MCP 工具 → Moonswell Core」的清单。停用立即生效，旧会话需手动刷新才能获得新增工具。「按需执行」遇到敏感或风险不明的操作时询问，「严格审核」逐项审核未获授权的风险操作。「完全访问」每次启用都要确认，启用后跳过可用工具的逐项审批，系统权限和人工接管要求仍生效。

审批时可选「本次允许」「本对话允许」或「拒绝」。本对话授权仅限当前分支、工具、目标、接收方和风险范围。重启进程或创建分支后须重新确认完全访问。从 Core 刷新清单会清除当前会话的旧限制和授权，并退出完全访问。升级后请核对旧会话权限。

## 哪些数据会发送出去

### 对话、模型同步和附件

点「同步模型」时，Moonswell 会先显示接收方。确认后，密钥卡上的服务地址会收到 API Key 和模型列表请求。Google 的模型同步和对话通过认证请求头发送密钥。

聊天请求包含模型 ID、消息和相关历史、选用的思考等级参数、附件和可用工具的定义。工具结果可随下一次模型请求一起发送。为已有会话切换服务时，该会话的历史也可能发给新服务。服务商负责模型访问和收费。

图片会缩放后发送，PDF 最多发送前四页的渲染图，文本文件会截取后发送。请求也可能包含文件名、主指令、附在对话上的指令、记忆卡的固定内容或索引，以及已启用技能的说明。获得授权的工具还可读取其他会话和记忆。

### 联网搜索和价格

搜索词会发给所用的搜索引擎。选用 Tavily 或 Brave Search 时，请求使用对应的密钥。回退搜索可使用 Bing 新闻、DuckDuckGo，新闻查询也可能用到 Google 新闻。抓取网页会访问目标网站，相关摘要可发给所选模型。在浏览器打开链接时，会使用浏览器自己的会话。

Moonswell 初始使用内置价格。手动刷新价格或调用相应工具时，App 会从 `models.dev` 获取公共价格目录。用量页按可用的用量数据和价格估算费用，实际账单由服务商提供。

### 应用更新

正式版默认在完成欢迎流程、应用可见时查询 GitHub 的公开稳定版。成功后 24 小时内不会再次自动检查，失败时会延后重试。可在「设置 → 应用更新」关闭自动检查或手动检查。GitHub 会收到网络请求和版本资源标识，检查更新无需发送聊天内容或模型密钥。手机会保存检查状态和更新信息。

选择下载后，应用核对文件大小、SHA-256、包名、版本、最低系统要求和签名身份，再由 Android 安装器请求确认。

### MCP、技能和 Termux

同步 MCP 工具时，配置的服务器会收到连接和工具发现请求，以及你提供的认证令牌。调用工具时，对应服务会收到工具名和参数，返回结果可进入聊天。从 GitHub 导入会读取仓库信息和文件，从 URL 导入技能会访问该网址。

通过 Termux 启动归档插件时，Moonswell 会核对软件包名和端口，显示要执行的操作供你确认，再把启动参数分别传给 Termux。插件随后可在 Termux 的权限范围内运行和连接外部服务。

### Phone Use、相册和设备工具

启用 Phone Use 后，Android 无障碍服务可以读取屏幕内容、请求截图、点击、滑动或输入。屏幕摘要或截图可能发给所选模型服务。需要确认时，可在对话或顶部胶囊查看请求。遇到密码、验证码或付款等敏感界面时由你接手。点「停止」可中止任务。

在 Android 14 及以上，Moonswell 会检查当前窗口是否允许捕获，并在检查后立即释放临时图像。遇到受保护的窗口，或在 Android 11–13 上需要读取或操作其他应用窗口时，由你手动完成。其他应用的自绘界面有时没有可识别的敏感标记。

相册工具可读取照片的名称、日期、相册和预览图，获准的候选缩略图可发给模型。使用按拍摄地点搜索时，照片坐标可能发给系统地理编码服务，搜索结果可包含地名或近似坐标。设备工具可按任务返回可启动的应用列表、设备状态或电池信息。

外部服务通常也能看到连接所需的 IP 地址和请求时间，数据处理地区、保存期限和删除方式由各服务商决定。添加兼容端点时，可以通过确认页面上的域名核对接收方。通过 GitHub 浏览项目网站或下载发行包时，适用 GitHub 的隐私说明。 [GitHub 隐私声明](https://docs.github.com/en/site-policy/privacy-policies/github-general-privacy-statement)

## 手机上保存什么

Moonswell 使用 Android 的应用私有存储，保存会话、工具记录、用量和估算费用、密钥卡配置、导入的文件和页面图、记忆、技能、指令和偏好设置。API Key、MCP 令牌和搜索密钥使用由 Android Keystore 保护的 AES-GCM 密钥加密。会话正文、附件和记忆由 Android 的应用存储隔离保护。审批和任务通知可能显示工具名称或任务内容，锁屏预览可在 Android 通知设置中调整。启用 Phone Use 后，顶部胶囊也可能在解锁屏幕上显示操作摘要和审批按钮。网页浏览记录由浏览器管理。

本机资料通常保留到你删除对应条目或清除存储。为便于恢复，Moonswell 会保留上一次保存的会话与配置快照。删除单个会话后，快照可能仍包含该会话，已导入的附件副本和单独保存的用量记录也可能继续保留。Android 备份配置把应用私有数据排除在云端自动备份和系统设备迁移之外。

调用记录独立保存在本地，即使还没有价格或服务商未返回完整用量。补充价格只重算可估费用，不会重发请求。联网搜索最多在内存里缓存 48 项结果，供三分钟内复用。应用进程退出后清空此缓存。

如有隐私问题，可通过仓库所有者的 GitHub 个人资料联系维护者。需要分享敏感信息的问题请走私密渠道。 [安全反馈方式](SECURITY.md)

## English

This guide covers Moonswell 1.0.3 for Android. Chats, imported files, and memories are stored on your phone. When you send a message, Moonswell sends the request to the model service you selected. Open **Settings → Privacy and data** to review how features use data and manage permissions.

### Manage access and data

- **Revoke access.** In **Settings → Privacy and data**, tap **Stop and revoke** and confirm. This stops the current task, revokes service and tool approvals across chats and returns Full access to Strict review. Data already sent and Android permissions remain unchanged. Manage photos, notifications and accessibility in Android settings.
- **Manage keys and plugins.** Replace or remove a key card in **Keys**. Manage memory, skills, and MCP connections in **Plugins**. To make an old key stop working, revoke it with the provider that issued it.
- **Delete a chat or clear data on this phone.** You can restore chats in Trash. Check linked branches and subtasks before deleting permanently. A recalled message may leave a draft or a branch. Completed actions and charges still stand. To clear local chats, imported files, settings, and credentials, go to **Android Settings → Apps → Moonswell → Storage → Clear storage**. Original files selected through the Android file picker stay in their original locations.
- **Manage data you’ve already shared.** Model, search, and plugin services manage the data they receive. Ask the relevant provider about its retention period or to delete its copy.

#### Tool and chat permissions

New chats inherit the Moonswell Core tool list. Disabling a tool takes effect immediately. Refresh an older chat to pick up additional tools. On demand asks about sensitive actions and unclear risks. Strict review checks each risky action without an existing grant. Full access requires confirmation each time you enable it, then skips individual prompts for enabled tools. Android permissions and manual takeover still apply.

You can allow once, allow for this chat within the scope of the request, or deny. A chat grant is scoped to the branch, tool, target, destination and risk. Restarting the process or creating a branch resets Full access. Refreshing from Core clears legacy restrictions and grants for the chat and turns off Full access. Review old chat permissions after upgrading.

### Data sent to other services

#### Chat, model sync, and attachments

When you tap **Sync Models**, Moonswell shows where the request will go. After you confirm, the endpoint on the key card receives the API key and a request for its model list. Google model sync and chat send the key in an authentication header.

Chat requests include the model ID, messages and relevant history, selected reasoning parameters, attachments, and definitions of the tools available to the model. A later model request can include tool results. If you switch services in an existing chat, its history can go to the new service. Your provider handles model access and billing.

Moonswell resizes images, renders up to the first four PDF pages, and sends excerpts of text files. Requests can include a filename, your main instructions, instructions attached to the chat, pinned memory content or a memory index, and descriptions of enabled skills. Tools you authorize can also read other chats and memories.

#### Web search and pricing

Search terms go to the search engines used. If you choose Tavily or Brave Search, the request uses the corresponding key. Fallback search can use Bing News or DuckDuckGo and may also use Google News for news topics. Fetching a webpage contacts that site. Relevant excerpts can go to the selected model. Links that open in a browser use that browser’s session.

Moonswell starts with a built-in price list. When you refresh prices or use the pricing tool, the app fetches a public catalog from `models.dev`. The usage screen estimates costs using available usage and pricing data. Your provider issues the bill.

#### App updates

After onboarding, the release build checks GitHub for public stable releases while the app is visible. Successful automatic checks are at least 24 hours apart. Failed checks can be retried later. Use **Settings → App updates** to disable automatic checks or check manually. GitHub receives network requests and release asset identifiers. Update requests contain no chat content or model credentials. The phone stores check status and update information.

When you choose to download, the app verifies size, SHA-256, package, version, minimum Android version and signing identity. Android asks you to confirm installation.

#### MCP, skills, and Termux

When you sync MCP tools, the server you configured receives connection and tool discovery requests, plus its authentication token if you supplied one. Tool calls send the tool name and arguments to that service, and results can appear in chat. Importing from GitHub retrieves repository metadata and files. Importing a skill from a URL contacts its host.

When you open an archived plugin in Termux, Moonswell checks the package name and port, shows what will run for your review, and passes the launch arguments separately to Termux. The plugin can then run with Termux’s permissions and connect to external services.

#### Phone Use, photo library, and device tools

With Phone Use enabled, Android accessibility can read screen content, request screenshots, tap, swipe or type. Screen summaries or screenshots may go to the selected model. Review requests in chat or the floating capsule. You take over for passwords, verification codes and payments. Tap **Stop** to end the task.

On Android 14 and later, Moonswell checks whether Android permits capture of the current window and releases the temporary image as soon as the check finishes. You handle protected windows and any step that needs access to another app’s window on Android 11–13. Custom screens in other apps can lack recognizable markers for sensitive content.

Photo library tools can read media names, dates, albums, and previews. With approval, candidate thumbnails can go to the model. Searching by capture location can send photo coordinates to the system geocoder and return place names or approximate coordinates. Device tools can return a list of launchable apps, device state, or battery information for the task.

External services can generally see connection details such as your IP address and the time of the request. Each provider sets its processing locations, retention periods, and deletion procedures. When adding a compatible endpoint, check the domain on the confirmation screen to see who will receive the request. GitHub’s privacy statement applies when you visit the project website or download a release through GitHub. [GitHub Privacy Statement](https://docs.github.com/en/site-policy/privacy-policies/github-general-privacy-statement)

### Data stored on your phone

Moonswell uses Android’s private app storage for chats, tool records, usage and estimated costs, key card settings, imported files and page images, memory, skills, instructions, and preferences. API keys, MCP tokens, and search keys are encrypted with an AES-GCM key protected by Android Keystore. Android’s app storage isolation protects chat text, attachments, and memories. Approval and task notifications can show a tool name or task details. Android’s notification settings control lock screen previews. With Phone Use enabled, the capsule can also show action summaries and approval buttons on the unlocked screen. Your browser manages its own history.

Local data generally stays on your phone until you delete the item or clear app storage. Moonswell keeps the previous snapshot of chats and settings for local recovery. After you delete a chat, it can remain in that snapshot, and copies of imported files and separate usage records can still be present. The Android backup configuration excludes private app data from Android cloud backup and system device-to-device transfer.

A separate local ledger records calls even when prices or usage details are missing. Adding prices recalculates available estimates without resending requests. Up to 48 search results can be cached in memory for three minutes. The search cache clears when the app process exits.

For a privacy question, reach the maintainer through the repository owner’s GitHub profile. Use a private channel for reports involving sensitive information. [Security reporting](SECURITY.md)
