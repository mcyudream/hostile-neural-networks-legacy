# Hostile Neural Networks Legacy 发布状态

- Legacy 作者：**yudream**；上游作者与来源见 [README](README.md)。
- 当前发行版本 **`6.5.1-cleanroom.5`** 合并战利品制造器的 JEI 配方并修复查询。
- 正式 Minecraft 1.12.2 / Cleanroom 0.4.0 / Java 25 客户端与专服验收已通过，见 [记录](LEGACY-VERIFICATION.md)。
- [`v6.5.1-cleanroom.5`](https://github.com/mcyudream/hostile-neural-networks-legacy/releases/tag/v6.5.1-cleanroom.5) 于 2026-11-29 由标签 CI 发布，已设为最新正式版。
- [发布提交](https://github.com/mcyudream/hostile-neural-networks-legacy/commit/5088dbb2d718f7800883d0fc61780874c1f9163d) 的 [主分支 CI](https://github.com/mcyudream/hostile-neural-networks-legacy/actions/runs/46233200757) 和 [标签发布 CI](https://github.com/mcyudream/hostile-neural-networks-legacy/actions/runs/46233308695) 均通过。CI、发行下载和本地验收的安装包一致，见 [核验记录](docs/releases/6.5.1-cleanroom.5-ci.json)。
- 上一正式发行 [`6.5.1-cleanroom.4`](https://github.com/mcyudream/hostile-neural-networks-legacy/releases/tag/v6.5.1-cleanroom.4) 的 CI 和下载核验见 [历史记录](docs/releases/6.5.1-cleanroom.4-ci.json)。
- CurseForge / Modrinth：尚未创建项目或上传版本。
- Loader Mod ID：`hostile-neural-networks-legacy`；保留资源空间：`hostilenetworks`。Ponder 前置 ID 为 `ponder-legacy`。

已验收安装包 SHA-256：`e37a45503e7f1978ecb750324178b776c64f5cbfcf29991a9bf2725c19fc6d12`。生产包、源码包和 `SHA256SUMS` 可由 `tools/prepare_release.py` 整理到 `build/release/`。标签 CI 强制核对安装包和四套运行报告，通过后自动上传这些发行资产。

`mcp` 开发包、验收 harness 和可选依赖不作为发行资产。安装依赖及 CodeChickenLib CRE 3.3.5 的要求见 [联动说明](docs/INTEGRATIONS.md)。
