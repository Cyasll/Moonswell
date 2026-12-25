# Moonswell 后续计划

## MCP Bridge · 手机与电脑协作

**后续版本，未排期。** 1.0.3 先交付 Android 本地体验。手机仍可用自己的 API Key 直接连接模型，也可以接入 MCP 工具。使用电脑上已登录的 CLI 驱动对话需要新的 Bridge 服务，正式版暂未开放。

### 第一阶段 · macOS 与 Codex

- [ ] 先完成 macOS 上的本地转发服务和 Codex 适配器。复用电脑上用户已经登录的 CLI，按其支持的方式选择模型。登录和订阅凭据留在电脑上。
- [ ] 把首次使用缩短为启动服务、手机配对、选择模型。验证一次性配对凭据、受保护的传输、设备身份、断开连接和撤销配对。
- [ ] 每个手机会话对应独立的电脑线程。由 Bridge 向 CLI 提供 MCP 工具，手机主动连接，按当前会话的 Moonswell Core 清单执行。新会话继承用户配置，禁用工具立即生效。
- [ ] 电脑按 CLI 会话策略审批，手机按本地会话权限审批。有效权限取两端交集。任一端拒绝、撤权或超时都终止对应请求。手机的「完全访问」仍受电脑策略和系统权限约束。
- [ ] 验证流式回复、审批、超时、停止与重连。断线恢复不能重复执行已完成的操作。分别呈现订阅用量与 API 费用。
- [ ] 经维护者确认后开展原生 macOS 联调，使用真实 Codex 会话验证最小配置流程和权限边界。补齐安装、排错、隐私说明和升级测试后，再评估正式开放。

### 后续适配

- [ ] Windows 转发服务。复用配对流程和权限测试。
- [ ] 评估 Claude Code 与 Antigravity。现有接口预留不代表已支持这两种运行环境。

[Android 调试协议](android-app/docs/computer-link-v1.md)记录了手机端的试验接口。[Python 参考实现](mcp-bridge/)和[旧版协议](protocol/spec.md)是独立的历史实现，不能据此假定可以直接配对。官方手机 App 的模型接入仅作研究设想，取决于厂商提供的授权接口。

## Android

- [ ] 继续在不同 Android 版本、挖孔和圆角屏设备上检查安装升级、隐私提示、输入法与 Phone Use 状态。
- [ ] 评估由用户保管密钥的加密导出与恢复，以及第三方插件权限的细分。

## English

Android 1.0.3 supports direct API connections and existing mobile MCP tools. The desktop MCP Bridge is planned for a later release. Start with macOS and an already signed-in Codex CLI. Keep credentials on the computer and apply the intersection of CLI policy and the phone’s chat permissions. Native validation, Windows, Claude Code and Antigravity remain open work. No launch date has been set.
