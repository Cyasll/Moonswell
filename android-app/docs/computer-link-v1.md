# Android 与电脑的连接协议 v1

这是从 Android 1.0.2 延续到 1.0.3 的调试协议草案，供模拟联调使用。电脑端 MCP Bridge 和原生验证见[后续计划](../../TODO.md)。仓库中的 Python 参考桥接使用[独立协议](../../protocol/spec.md)，请勿据此假定两者互通。实现位于 `app/src/main/java/com/moonswell/app/computer/`。本版只在调试构建开放入口。发布构建关闭 `COMPUTER_PREVIEW`，未通过原生联调前请保持关闭。

下文描述计划中的两端行为。手机主动连接电脑。电脑负责独立的 Codex 线程、模型和审批，手机负责展示及执行获准的 Core 工具。文中的方法名属于两端的内部约定。电脑将工具调用映射到标准 MCP，手机无需开放端口。直连 API 时不需要电脑在线。只注册 Codex 适配器。Antigravity 和 Claude Code 仅预留标识和接口。

## 配对

1. 用户在受信任的电脑上生成一次性二维码，手机用相机扫码或选取二维码图片。内容为 `moonswell-pair:` 紧接一个 JSON 对象。两端必须核对显示的设备名与短码。
2. 顶层字段包括整数 `v=1`、`endpoint`、`ticket`、UTC 时间戳 `expiresMs`。手机拒绝过期、剩余有效期超过 300 秒或长度超过 6,200 字符的二维码。电脑应原子地消费一次性凭据，重复时返回 `USED`。
3. `endpoint` 含稳定标识 `bridge`、显示名 `name`、`address` 与 `certificate`。地址采用 `wss://<私有 IPv4>:<端口>/moonswell/v1`，仅限 10/8、172.16/12、192.168/16。调试测试另允许 127.0.0.1。不使用 DNS 别名、代理或重定向。证书为有效 X.509 DER 的 Base64URL 编码，证书的 IP SAN 应匹配地址。手机以扫码证书作为该连接的信任锚，保留主机名验证和公钥固定。
4. 配对短码的输入依次为 `Moonswell/v1`、`bridge`、`name`、`address`、`certificate`、`ticket` 和十进制 `expiresMs`。各项用一个 LF 分隔，末尾无 LF。对 UTF-8 字节计算 SHA-256，取前 4 字节的大写十六进制文本，中间插入一个空格。
5. `ticket` 与配对后的 `token` 均须满足 `[A-Za-z0-9_-]{32,256}`。每次配对产生全新手机标识 `phone` 和配对标识 `pair`。手机凭据由 Android Keystore 保护，单独保存在不可备份目录。任何一端都不应记录二维码内容、短码、凭据、聊天正文、图片或原始 RPC 异常。

## 消息与连接

使用 JSON-RPC 2.0 文本消息。手机请求的 `id` 为连接代次 UUID 加连字符与自增序号，回包原样返回这个字符串。成功响应的 `result` 为对象。失败响应的 `error.reason` 对应 `LinkProblem` 枚举，例如 `EXPIRED`、`USED`、`AUTH`、`MODEL`、`QUOTA`、`ISOLATION`、`REVOKED`。手机只显示本地化原因。通知省略 `id`。每次连接使用全新 `generation`。

| 手机方法 | 请求 | 电脑响应 |
| --- | --- | --- |
| `device.pair` | `v, generation, bridge, phone, ticket` | 回显前四项并返回 `pair, token` |
| `device.open` | `v, generation, bridge, phone, pair, token` | 校验后回显除 token 以外的五项 |
| `harness.status` | `harness=codex, generation` | `harness, login, account, isolated, version, tools, forks`，可选 `remainingPercent, exhausted` |
| `models.list` | 与状态查询相同 | `models` 数组和可选 `defaultModel` |
| `device.revoke` | 与 open 相同，可通过新连接直接发送 | `pair, revoked=true`。手机优先使本地凭据失效。电脑未确认时需单独在电脑上撤销 |

- `login` 取 `chatgpt`、`apiKey`、`other`、`signedOut` 或未知值。仅前两种且 `isolated=true` 时才请求模型。电脑应提供稳定的不透明账号标识。会话绑定和后续帧中的 `account` 是 `CHATGPT:<账号标识>` 或 `API_KEY:<账号标识>`。同名账号改变计费来源也要重新选定。用尽额度、账号变更、模型消失或未确认隔离时拒绝发送。
- 最多 512 个不同 ID 的模型。模型包含 `id`、可选 `label`、至多 16 个不同的 `reasoning` 线值、可选 `defaultReasoning`、布尔值 `images, tools` 和可选 `context` 窗口。模型与会话通过稳定 ID 匹配。额度缺失时不猜测余量。
- 电脑可发 `ping` 通知，手机回 `pong` 并附当前 `generation`。电脑可推送 `device.revoked` 中断连接。手机使用 18 秒 WebSocket 心跳。普通请求默认超时 15 秒。等待工具或审批时收发循环仍需处理心跳、断开和取消。
- 入站单帧最多 1,048,576 个 UTF-16 代码单元，事件队列最多 128 条、合计 4,194,304 个代码单元。出站最多 12,000,000 个代码单元。遇到二进制、未知方法或超限时停止连接。

## 会话和轮次

会话请求携带 `bridge, phone, pair, generation, account, harness, session, branch`。其中 `session` 是当前会话 ID，`branch` 为会话树的 `rootId`，两项联合分辨同属一棵树的各个分支。绑定不能随用户切换聊天页而改变。

- `session.create` 创建新线程。无精确检查点时，可附带发往同一电脑的历史文本 `prefix`，元素为 `{role, text}`。不重放旧工具和旧附件。
- `session.resume` 传入 `thread` 和已完成回复的游标 `after`。发现上轮状态未核实时，先用 `thread, turn, verifyOnly=true` 查询。对端应回显这两个 ID 及 `settled=true`。未确认时不开始新一轮。
- `session.fork` 传入 `parent` 与历史游标 `after`，返回新线程。恢复与分支操作必须回显精确游标。以上三个常规方法都要回显 `session, branch, account`，返回 `isolated=true, thread` 和可选用量基准 `baseline`。
- 轮次绑定包含 **bridge、pair、phone、generation、account、session、branch、thread、turn**。每个轮次事件、审批及工具往返都必须携带这些字段。接收方验证整组绑定。
- `turn.start` 追加 `model, text, images, tools, policy, permissionRevision`，按能力附带 `reasoning` 和 `instructions`。图片列表元素含 `mimeType` 与 Base64 `data`。当前轮只发送增量，手机不另行启动 API 请求。模型不接受图片时阻止含图片或 PDF 页面图的提交。对端在 30 秒内回显轮次绑定和 `accepted`，拒绝时给出 `reason`。
- 手机通过通知 `turn.pause` 与 `turn.continue` 表达暂停和恢复。手机会先冻结本地动作。停止时发送 `turn.cancel` 并等待绑定一致的 `settled=true` 回执，超时 3.5 秒。未收到回执时保留待核实状态。

## 事件和工具

电脑按顺序发送 `turn.event` 通知，参数为轮次绑定、从 1 开始的连续整数 `seq`、下列 `type` 及相应业务字段。手机完成处理后以 `turn.ack` 通知确认最后一个处理完的序号。重复事件只补回确认。出现缺号或收流掉线且工具未在执行时，手机尝试新连接，通过 `turn.resume` 传入新绑定及已确认的 `after` 序号。电脑回显绑定和序号，返回 `replay=true` 后只补发缺失事件。已经有副作用却丢失回执时，先核实任务进度。

| 事件 | 内容与约束 |
| --- | --- |
| `text.delta` 和 `summary.delta` | `text` 为可展示正文或公开摘要。两者合计低于 4,000,000 字符。不要传递私有思维链 |
| `tools.list` | 带 `call`。手机请求同名方法，回传 `call, tools`，对端回显 `call`。列表项含 `name, description, inputSchema` |
| `tools.call` | 带 `call, tool, arguments, cli`。需要 CLI 审批时附 `approval`。参数为对象，序列化后最多 200,000 字符。路由和权限字段由通道提供 |
| `usage.update` | `scope` 为 turn 或 thread，另含累计 `input, output` 和可选 `cacheRead, cacheWrite, reasoning`。thread 范围需提供同口径的 baseline。推理已包含在输出内。缺失、倒退或无法核对的值不增加统计 |
| `completed` | 带精确的回复游标 `cursor`。至少有正文或工具记录 |
| `failed` | 带 `settled` 与 `reason`。未确认结束时进入待核实流程 |

### 审批与结果

- `policy` 使用 `STRICT`、`ON_DEMAND`、`FULL_ACCESS`。工具来自已开启的 Moonswell Core，受会话创建时的快照、当前设置及系统能力约束。禁用后立即收窄。该通道不提供手机第三方 MCP、凭据或子会话创建工具。
- 远程点击、滑动、输入、等待和交还控制只返回动作结果。即使手机处于完全访问模式，也不附带界面树。需要读屏时单独请求 `phone_ui_tree` 或 `phone_screenshot`，重新执行双方的权限检查。手机不会向电脑公布 `include_ui_after`，会拒绝要求一并读屏的旧调用。
- 不接收图片的模型不提供截图或相册缩略图工具。相册搜索只返回匹配的元数据。缩略图须另行请求，只能引用本轮获准搜索的候选项，每次最多六个，混入未知编号会拒绝整次查看。聊天只显示已核对的本地媒体卡片。
- 电脑对每个调用独立给出 `cli=allow`、`ask` 或 `deny`。缺失或未知值禁止执行。任一端禁止即拒绝，任一端需要批准即等待。允许范围受当前配对、会话、工具、目标、接收方、风险及权限修订号约束。CLI 的 `ask` 即使手机之前允许过也要确认。
- 电脑要求审批时，手机通过 `approval.resolve` 提交 `approval, call, decision`。决定为 `ALLOW_ONCE`、`ALLOW_SESSION` 或 `DENY`。只有绑定一致、原样回显这三个字段、`approved=true` 且用户没有拒绝时，允许继续检查并执行。手机的决定不改变电脑的独立策略。
- 手机用 `tools.result` 返回 `call, error, denied, text`，需要且允许时附 `images`。对端回显 `call` 和 `received=true`。每次调用都要使用轮次内唯一的 ID。重复投递不得触发第二次外部写操作。审批和常规结果各等待至多 30 秒。

## 联调边界

当前证据来自 Android 测试、合成的 WSS 对端及模拟模型。正式启用前仍需验证真实电脑端单次配对、隔离、模型权限、取消、断线补发、扣费来源和撤销。真实 Codex 登录、Mac 安装包及原生 Bridge 未纳入上述模拟验证。
