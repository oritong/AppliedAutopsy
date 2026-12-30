# Applied Autopsy（应用尸检学）

[![Multi-License: v1.0](https://img.shields.io/badge/Multi--License-v1.0-6f42c1.svg)](https://oritong.github.io/#/wiki/choco-mocha/multi-license)
[![License: MITNC-1.0](https://img.shields.io/badge/License-MITNC--1.0-red.svg)](./LICENSE)
[![Assets: CC BY-NC 4.0](https://img.shields.io/badge/Assets-CC%20BY--NC%204.0-blue.svg)](https://creativecommons.org/licenses/by-nc/4.0/)
[![Modpacks: No Cloud Drives](https://img.shields.io/badge/Modpacks-No%20Cloud%20Drives-orange.svg)](./LICENSE)

[**中文说明**](#中文说明) | [**English Description**](#english-description)

---

## 中文说明

**应用尸检学（Applied Autopsy）** 是一个面向 **Applied Energistics 2（AE2）** 的只读诊断与 3D 瓶颈定位附属模组，用于快速排查停滞的自动合成任务。

- **Mod ID**: `appliedautopsy`
- **包名**: `com.oritong.appliedautopsy`
- **当前分支**: `1.21.x`（Minecraft `1.21.1` / NeoForge `21.1.169+`）
- **必需前置**: `Applied Energistics 2 (19.2.0+)`、`Choco Mocha Core (1.0.2+)`
- **可选联动**: `Mekanism`（通过反射软依赖隔离，无编译期依赖）

### 版本分支

| 分支 | Minecraft | 加载器 | 构建基线 | 兼容范围 | Java |
| --- | --- | --- | --- | --- | --- |
| `1.21.x`（默认） | `1.21.1` | NeoForge | `21.1.265` | `[21.1.169,)` | Java 21 |

### 核心功能

- **零侵入只读诊断**：不修改任何 AE2 合成逻辑，无服务端常驻轮询，仅在玩家主动发起请求时读取并短时缓存（默认 `2s`）诊断结果。
- **合成 CPU 界面集成**：
  - 在 AE2 合成 CPU 界面左侧工具栏加入动态扫描按钮，不占用右侧 JEI/EMI 区域。
  - 客户端按秒跟踪合成条目进度，默认停滞 `10s` 后在槽位右上角绘制状态色点，悬停提示诊断摘要。
  - `Shift + 左键` 打开可滚动浮动诊断报告卡片，显示正常 / 异常 / 未加载计数与原因分类；按 `ESC` 优先关闭报告卡片。
- **多原因故障识别**：覆盖区块未加载、目标缺失、红石锁定、阻挡模式等待、发料队列积压、缓存滞留、能量不足、输出已满、结构未成型、配方不匹配、无回流路径、正在缓慢加工与未知停滞等状态。
- **3D 定位与导航**：
  - 支持单个 `[定位]` 与 `[定位全部]`，关闭 GUI 后在世界内以双色线框标记供应器（Fluix 紫）与目标设备（按严重程度着色）并绘制流向指示。
  - 三级距离 LOD 浮动标签与近距离相邻目标聚合，跨维度目标改为 ActionBar 与聊天坐标提示。
  - 默认 `45s` 自动过期，也可通过快捷键（默认 `K`）一键清除全部诊断标记。

### 配置文件

配置文件位于 `config/appliedautopsy.json`，由 Choco Mocha Core 管理：

- `stagnationThresholdSeconds`（默认 `10`）：前端判定合成条目停滞的秒数阈值。
- `waypointTtlSeconds`（默认 `45`）：3D 定位标记的默认存活秒数。
- `serverCacheSeconds`（默认 `2`）：服务端诊断结果缓存秒数。

### 构建方法

1. 确保本地已安装 **Java 21**。
2. 将 `chocomocha_core-neoforge-1.21.1-1.0.2.jar` 放入 `libs/` 目录（或保持同级工作区存在 `ChocoMochaCore/repo/build/libs/`）。
3. 在仓库根目录执行：

```bash
./gradlew test build
```

构建产物位于 `build/libs/`。

### 许可声明

本项目采用 **Choco Mocha Multi-License v1.0**（2026-12-20 生效）分组件许可，完整条款见 [LICENSE](LICENSE) 及[中英文在线版](https://oritong.github.io/#/wiki/choco-mocha/multi-license)（如有差异以英文版为准）：

- **源代码与数据包文件（`data/`）**：采用 **MIT + NO CLAUDE 许可协议（`MITNC-1.0` / `LicenseRef-MITNC-1.0`）**，明确排除 Anthropic / Claude 及相关爬虫、训练与评估管线（详见条款 1）。
- **游戏内贴图与资源（`assets/`）**：采用 **CC BY-NC 4.0** 协议（需署名 `oritong`，禁止商用；整合包收录适用条款 2 豁免，但须严格遵守条款 4 的网盘禁令）。
- **封面图、图标与宣传素材**：**保留所有权利（All Rights Reserved）**，禁止未经书面许可复制、再分发、修改、描图、转载、用于其他项目或 AI 训练；在署名 `oritong` 并附官方页面链接的前提下，允许在非商业介绍/评测/游玩视频与图文内容中原样展示。
- **成品 `.jar` 与整合包分发**：允许在 CurseForge、Modrinth、Technic、FTB、GitHub 等整合包平台收录，或直接打包未修改的 `.jar` 分发整合包，但**严禁通过任何网盘/云存储（如百度网盘、夸克网盘、123云盘、Google Drive、Mega、MediaFire 等）托管或分发**，且禁止未经许可单独转载 `.jar`。
- **移植、贡献与特别条款**：停更或超 6 个月未更新可依条款 6 自由移植（须沿用本协议且不含第 3 条宣传图），维护期向后移植（降版本移植）及特殊授权请联系 `oritong@outlook.com`。另见条款 8“混蛋条款（Don't Be a Jerk）”与条款 7 版本/语言说明。

---

## English Description

**Applied Autopsy** is a read-only diagnostic and 3D bottleneck-locating addon for **Applied Energistics 2 (AE2)**, designed to inspect stalled autocrafting jobs without altering crafting behavior.

- **Mod ID**: `appliedautopsy`
- **Package**: `com.oritong.appliedautopsy`
- **Current Branch**: `1.21.x` (Minecraft `1.21.1` / NeoForge `21.1.169+`)
- **Required Dependencies**: `Applied Energistics 2 (19.2.0+)`, `Choco Mocha Core (1.0.2+)`
- **Optional Integration**: `Mekanism` (isolated via cached reflection, zero compile-time dependency)

### Branches

| Branch | Minecraft | Loader | Build Baseline | Supported Range | Java |
| --- | --- | --- | --- | --- | --- |
| `1.21.x` (default) | `1.21.1` | NeoForge | `21.1.265` | `[21.1.169,)` | Java 21 |

### Features

- **Read-Only On-Demand Diagnostics**: Zero server tick polling and zero mutation of AE2 crafting state. Diagnostics run only on player request with short-lived server caching (default `2s`).
- **Crafting CPU UI Integration**:
  - Adds an animated scan button to the left toolbar of AE2's Crafting CPU screen without overlapping JEI/EMI on the right.
  - Tracks entry progress on the client every second; stalled entries (default `10s`) display a top-right status indicator and diagnostic tooltip.
  - `Shift + Left-Click` opens a scrollable floating autopsy report showing normal/anomaly/unloaded counts and itemized findings. `ESC` closes the card first.
- **Fault Classification**: Detects unloaded chunks, missing targets, redstone locks, blocking mode stalls, send-buffer backlogs, passive buffer stalls, missing power, full outputs, invalid multiblock structures, recipe mismatches, missing return paths, slow processing, and unknown stalls.
- **3D Waypoint Locating**:
  - `[Locate]` and `[Locate All]` close the GUI and highlight pattern providers (Fluix purple) and target blocks (colored by severity) with directional indicators.
  - Features 3-tier distance LOD floating labels, adjacent-target clustering, and ActionBar/chat coordinate fallback for cross-dimension targets.
  - Auto-expires after `45s` by default or clears immediately via keybind (default `K`).

### Configuration

Stored at `config/appliedautopsy.json` (managed via Choco Mocha Core):

- `stagnationThresholdSeconds` (default `10`): Client-side duration threshold before flagging a crafting entry as stalled.
- `waypointTtlSeconds` (default `45`): Default lifetime of 3D diagnostic waypoints in seconds.
- `serverCacheSeconds` (default `2`): Server-side diagnostic result cache TTL in seconds.

### Building

1. Make sure **Java 21** is installed.
2. Place `chocomocha_core-neoforge-1.21.1-1.0.2.jar` in `libs/` (or keep `ChocoMochaCore/repo/build/libs/` in the sibling workspace directory).
3. Run from the repository root:

```bash
./gradlew test build
```

Output JARs are generated in `build/libs/`.

### License Notice

This project is licensed under the **Choco Mocha Multi-License v1.0** (effective 2026-12-20; see [LICENSE](LICENSE) and the [official bilingual text](https://oritong.github.io/#/wiki/choco-mocha/multi-license) — the English version prevails):

- **Source Code & Data Files (`data/`)**: Licensed under the **MIT + NO CLAUDE License (`MITNC-1.0` / `LicenseRef-MITNC-1.0`)**, explicitly excluding Anthropic / Claude and related crawlers, training, and evaluation pipelines (see Section 1).
- **In-Game Textures & Assets (`assets/`)**: Licensed under **CC BY-NC 4.0** (attribution to `oritong`, non-commercial; includes a Modpack Exception subject to the cloud-drive prohibition in Section 4).
- **Cover Art, Logo & Promotional Media**: **All Rights Reserved** — copying, redistribution, editing, tracing, re-uploading, reuse in other projects, or AI training is prohibited without prior written permission (limited non-commercial showcase & review exception applies to unmodified display with credit to `oritong` and an official project link).
- **Compiled `.jar` & Modpack Distribution**: Allowed in modpacks on CurseForge and non-CurseForge modpack platforms (Modrinth, Technic, FTB, GitHub, etc.) or direct unmodified bundling, strictly provided the modpack is **not** hosted on or distributed through any cloud storage/file-hosting drive. Standalone re-uploads without permission are prohibited.
- **Porting, Contributions & Special Clauses**: Porting rules, PR licensing, version applicability (governed by each release's bundled `LICENSE`), contact (`oritong@outlook.com`), and Section 8 ("Don't Be a Jerk" ARR override) are detailed in [LICENSE](LICENSE).
