# Moonswell 隐私与数据

适用于 Moonswell 1.0 Android 版。会话、导入的文件和记忆保存在手机上。发送消息时，Moonswell 把请求发给你选定的模型服务。你可以在「设置 → 隐私与数据」查看数据用途和管理授权。 [English](#english)

## 管理授权和数据

- **停止任务并撤回授权。** 在「设置 → 隐私与数据」点「停止任务并撤回授权」，即可停止正在运行的任务并清除 App 内的授权。点「系统应用设置」可调整照片或通知权限。Phone Use 的无障碍服务可在 Android 的无障碍设置中关闭。
- **管理密钥和插件。** 在「密钥」更换或移除密钥卡，在「插件」管理记忆、技能和 MCP 连接。如果要让旧密钥失效，请在签发它的服务商处撤销。
- **删除会话或清除本机数据。** 单个会话可在会话管理中删除。如需清除本机的聊天、导入文件、设置和凭据，请打开 Android 的「设置 → 应用 → Moonswell → 存储 → 清除存储」。从系统文件选择器选取的原始文件仍由原来的存储位置管理。
- **管理已经发送的数据。** 模型、搜索和插件服务各自管理收到的数据。如需查询保存期限或删除服务端的副本，请联系对应的服务商。

## 哪些数据会发送出去

### 对话、模型同步和附件

点「同步模型」时，Moonswell 会先显示接收方。确认后，密钥卡上的服务地址会收到 API Key 和模型列表请求。Google 的模型同步和对话通过认证请求头发送密钥。

聊天请求包含模型 ID、消息和相关历史、选用的思考等级参数、附件和可用工具的定义。工具结果可随下一次模型请求一起发送。为已有会话切换服务时，该会话的历史也可能发给新服务。服务商负责模型访问和收费。

图片会缩放后发送，PDF 最多发送前四页的渲染图，文本文件会截取后发送。请求也可能包含文件名、主指令、附在对话上的指令、记忆卡的固定内容或索引，以及已启用技能的说明。获得授权的工具还可读取其他会话和记忆。

### 联网搜索和价格

搜索词会发给所用的搜索引擎。选用 Tavily 或 Brave Search 时，请求使用对应的密钥。回退搜索可使用 Bing 新闻、DuckDuckGo，新闻查询也可能用到 Google 新闻。抓取网页会访问目标网站，相关摘要可发给所选模型。在浏览器打开链接或 Remote 页面时，会使用浏览器自己的会话。

Moonswell 初始使用内置价格。手动刷新价格或调用相应工具时，App 会从 `models.dev` 获取公共价格目录。用量页按可用的用量数据和价格估算费用，实际账单由服务商提供。

### MCP、技能和 Termux

同步 MCP 工具时，配置的服务器会收到连接和工具发现请求，以及你提供的认证令牌。调用工具时，对应服务会收到工具名和参数，返回结果可进入聊天。从 GitHub 导入会读取仓库信息和文件，从 URL 导入技能会访问该网址。

通过 Termux 启动归档插件时，Moonswell 会核对软件包名和端口，显示要执行的操作供你确认，再把启动参数分别传给 Termux。插件随后可在 Termux 的权限范围内运行和连接外部服务。

### Phone Use、相册和设备工具

开启 Phone Use 后，Android 无障碍服务可以读取其他应用的屏幕内容、请求截图、点击或输入。选择会话的「全自动」后，常规操作可自动执行，屏幕摘要或截图可发送给所选模型服务。其他模式仍会请求屏幕访问授权。遇到密码、验证码或付款等敏感界面时由你手动接管。你也可以随时点击悬浮的「停止」。

在 Android 14 及以上，Moonswell 会检查当前窗口是否允许捕获，并在检查后立即释放临时图像。遇到受保护的窗口，或在 Android 11–13 上需要读取或操作其他应用窗口时，由你手动完成。其他应用的自绘界面有时没有可识别的敏感标记。

相册工具可读取照片的名称、日期、相册和预览图，获准的候选缩略图可发给模型。使用按拍摄地点搜索时，照片坐标可能发给系统地理编码服务，搜索结果可包含地名或近似坐标。设备工具可按任务返回可启动的应用列表、设备状态或电池信息。

外部服务通常也能看到连接所需的 IP 地址和请求时间，数据处理地区、保存期限和删除方式由各服务商决定。添加兼容端点时，可以通过确认页面上的域名核对接收方。通过 GitHub 浏览项目网站或下载发行包时，适用 GitHub 的隐私说明。 [GitHub 隐私声明](https://docs.github.com/en/site-policy/privacy-policies/github-general-privacy-statement)

## 手机上保存什么

Moonswell 使用 Android 的应用私有存储，保存会话、工具记录、用量和估算费用、密钥卡配置、导入的文件和页面图、记忆、技能、指令和偏好设置。API Key、MCP 令牌和搜索密钥使用由 Android Keystore 保护的 AES-GCM 密钥加密。会话正文、附件和记忆由 Android 的应用存储隔离保护。审批和任务通知可能显示工具名称或任务内容，锁屏预览可在 Android 通知设置中调整。系统通知不可用时，已启用的 Phone Use 可在解锁屏幕上显示通用审批提醒。点按提醒会打开待审批会话。网页浏览记录由浏览器管理。

本机资料通常保留到你删除对应条目或清除存储。为便于恢复，Moonswell 会保留上一次保存的会话与配置快照。删除单个会话后，快照可能仍包含该会话，已导入的附件副本和单独保存的用量记录也可能继续保留。1.0 的 Android 备份配置把应用私有数据排除在云端自动备份和系统设备迁移之外。

用量统计保留最近 10,000 条记录。联网搜索最多在内存里缓存 48 项结果，供三分钟内复用。退出应用进程后会清空该缓存。

如有隐私问题，可通过仓库所有者的 GitHub 个人资料联系维护者。需要分享敏感信息的问题请走私密渠道。 [安全反馈方式](SECURITY.md)

## English

This guide covers Moonswell 1.0 for Android. Chats, imported files, and memories are stored on your phone. When you send a message, Moonswell sends the request to the model service you selected. Open **Settings → Privacy and data** to review how features use data and manage permissions.

### Manage access and data

- **Stop a task and revoke access.** In **Settings → Privacy and data**, tap **Stop and revoke authorizations** to stop the running task and clear permissions granted within Moonswell. Use **Android app settings** to adjust photo or notification permissions. You can turn off the Phone Use service in Android’s Accessibility settings.
- **Manage keys and plugins.** Replace or remove a key card in **Keys**. Manage memory, skills, and MCP connections in **Plugins**. To make an old key stop working, revoke it with the provider that issued it.
- **Delete a chat or clear data on this phone.** Use the conversation manager to delete a chat. To clear local chats, imported files, settings, and credentials, go to **Android Settings → Apps → Moonswell → Storage → Clear storage**. Original files selected through the Android file picker stay in their original locations.
- **Manage data you’ve already shared.** Model, search, and plugin services manage the data they receive. Ask the relevant provider about its retention period or to delete its copy.

### Data sent to other services

#### Chat, model sync, and attachments

When you tap **Sync Models**, Moonswell shows where the request will go. After you confirm, the endpoint on the key card receives the API key and a request for its model list. Google model sync and chat send the key in an authentication header.

Chat requests include the model ID, messages and relevant history, selected reasoning parameters, attachments, and definitions of the tools available to the model. A later model request can include tool results. If you switch services in an existing chat, its history can go to the new service. Your provider handles model access and billing.

Moonswell resizes images, renders up to the first four PDF pages, and sends excerpts of text files. Requests can include a filename, your main instructions, instructions attached to the chat, pinned memory content or a memory index, and descriptions of enabled skills. Tools you authorize can also read other chats and memories.

#### Web search and pricing

Search terms go to the search engines used. If you choose Tavily or Brave Search, the request uses the corresponding key. Fallback search can use Bing News or DuckDuckGo and may also use Google News for news topics. Fetching a webpage contacts that site. Relevant excerpts can go to the selected model. Links and Remote pages that open in a browser use that browser’s session.

Moonswell starts with a built-in price list. When you refresh prices or use the pricing tool, the app fetches a public catalog from `models.dev`. The usage screen estimates costs using available usage and pricing data. Your provider issues the bill.

#### MCP, skills, and Termux

When you sync MCP tools, the server you configured receives connection and tool discovery requests, plus its authentication token if you supplied one. Tool calls send the tool name and arguments to that service, and results can appear in chat. Importing from GitHub retrieves repository metadata and files. Importing a skill from a URL contacts its host.

When you open an archived plugin in Termux, Moonswell checks the package name and port, shows what will run for your review, and passes the launch arguments separately to Termux. The plugin can then run with Termux’s permissions and connect to external services.

#### Phone Use, photo library, and device tools

With Phone Use enabled, Android accessibility can read another app’s visible content, request a screenshot, tap, or type. In **Turbo**, routine actions run automatically, and screen summaries or screenshots can go to the selected model service. Other modes still ask for screen access. You take over on sensitive screens such as passwords, verification codes, or payment. You can tap the floating **Stop** button at any time.

On Android 14 and later, Moonswell checks whether Android permits capture of the current window and releases the temporary image as soon as the check finishes. You handle protected windows and any step that needs access to another app’s window on Android 11–13. Custom screens in other apps can lack recognizable markers for sensitive content.

Photo library tools can read media names, dates, albums, and previews. With approval, candidate thumbnails can go to the model. Searching by capture location can send photo coordinates to the system geocoder and return place names or approximate coordinates. Device tools can return a list of launchable apps, device state, or battery information for the task.

External services can generally see connection details such as your IP address and the time of the request. Each provider sets its processing locations, retention periods, and deletion procedures. When adding a compatible endpoint, check the domain on the confirmation screen to see who will receive the request. GitHub’s privacy statement applies when you visit the project website or download a release through GitHub. [GitHub Privacy Statement](https://docs.github.com/en/site-policy/privacy-policies/github-general-privacy-statement)

### Data stored on your phone

Moonswell uses Android’s private app storage for chats, tool records, usage and estimated costs, key card settings, imported files and page images, memory, skills, instructions, and preferences. API keys, MCP tokens, and search keys are encrypted with an AES-GCM key protected by Android Keystore. Android’s app storage isolation protects chat text, attachments, and memories. Approval and task notifications can show a tool name or task details. Android’s notification settings control lock screen previews. When notifications are unavailable, the enabled Phone Use service can display a generic approval reminder on the unlocked screen. Tapping it opens the chat with the pending approval. Your browser manages its own history.

Local data generally stays on your phone until you delete the item or clear app storage. Moonswell keeps the previous snapshot of chats and settings for local recovery. After you delete a chat, it can remain in that snapshot, and copies of imported files and separate usage records can still be present. The 1.0 backup configuration excludes private app data from Android cloud backup and system device-to-device transfer.

The app keeps the latest 10,000 usage records. It also caches up to 48 search results in memory for reuse within three minutes. The search cache clears when the app process exits.

For a privacy question, reach the maintainer through the repository owner’s GitHub profile. Use a private channel for reports involving sensitive information. [Security reporting](SECURITY.md)
