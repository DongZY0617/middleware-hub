# Documentation

Design docs are currently written in Simplified Chinese. Each entry has a one-line English summary; translation PRs are welcome.

| File | 内容 | English summary |
|---|---|---|
| [01-设计思路与架构.md](01-设计思路与架构.md) | 定位、痛点、descriptor、分层架构、注册表分层、演进路线 | Problem framing, descriptor model, layered architecture, registry layering and roadmap. |
| [02-页面设计与视觉方案.md](02-页面设计与视觉方案.md) | 基于公开优秀产品设计的视觉系统、页面结构与交互原则 | UI design system and interaction rules derived from public design references (Linear, Fly.io, Raycast, Warp, Railway, Grafana). |
| [03-实现原理与技术栈.md](03-实现原理与技术栈.md) | 编排引擎、健康探针、跨平台适配器、技术栈取舍、能力边界 | Orchestration engine, health probes, cross-platform adapters, tech-stack trade-offs and capability boundaries. |
| [04-开源化设计.md](04-开源化设计.md) | 开源定位、目标用户、默认值原则、分发方式、扩展点、治理与路线 | Open-source positioning, target users, safe-defaults principles, distribution, extension points and governance. |

## Local-only notes

`docs/local/` is git-ignored. It holds machine-specific scan outputs and personal notes so they never reach a public repository. A sample local scan lives there for the current checkout only.
