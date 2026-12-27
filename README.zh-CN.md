# Middleware Hub

[![CI](https://github.com/DongZY0617/middleware-hub/actions/workflows/ci.yml/badge.svg)](https://github.com/DongZY0617/middleware-hub/actions/workflows/ci.yml)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)
![Java 17+](https://img.shields.io/badge/Java-17%2B-orange)

**给 Java 开发者用的本地中间件控制台 —— MySQL、Redis、Kafka、Nacos、Seata、XXL-JOB、Elasticsearch、Nginx、Tomcat 等。**

Middleware Hub 不负责安装，也不碰生产环境。它用一份份小 YAML 描述你电脑上已有的服务，按依赖顺序启停，用真实健康探针代替 `sleep`，并把这些散落各处的服务收进一个克制、键盘优先的控制台。

> English README: [README.md](README.md)

## 解决什么问题

- 中间件安装包、启动脚本、端口、配置散落各处；
- 启动有先后顺序（MySQL → Nacos → Seata），端口冲突发现太晚；
- 「到底就绪了没」靠 sleep 几秒去赌；
- 日志分散在多个窗口，控制台入口散落在书签；
- Kafka、Elasticsearch 吃内存，不用时希望一键休眠。

## 功能（v0.1）

- **Descriptor 注册表**：仓库自带跨平台模板 + 本机覆盖文件 + 页面新增。
- **依赖感知编排**：拓扑排序与环检测、按序启动、逆序停止、失败中止下游。
- **真实健康探针**：`tcp`、`http`（状态码 + 响应体）、`cli`（退出码 + 输出匹配）。
- **端口预检**：启动前报告占用端口的 PID。
- **可插拔后端**：`local-process`、`windows-service`、`systemd`、`docker`（Compose）、`embedded`（仅展示）。
- **实时控制台**：SSE 推送状态、服务日志尾部、操作块（命令/耗时/输出）、SQLite 审计时间线。
- **配置生成**：按场景生成 `application-local.yml` 片段。
- **场景管理**：页面可新建、编辑、隐藏/删除场景，写入 `~/.mwhub/user-registry.yaml`。`installed` 属于 descriptor 而非场景，因此引用不同 descriptor 的场景会显示不同安装状态。
- **只读本机扫描**：发现系统服务、`PATH` 上的二进制与安装目录。
- **默认仅本机**：只监听 `127.0.0.1`，无遥测、无外联、可离线运行。
- **中英双语界面**：词典位于 `src/main/resources/static/i18n/`，顶栏切换或使用 `?lang=en-US`。

## 界面截图

以下截图来自演示注册表（`scripts/demo/demo-registry.yaml`），未触碰任何真实服务。

| 服务页（中文） | 服务页（英文） | 配置双视图 |
|---|---|---|
| ![服务页 中文](docs/screenshots/console-services-zh.png) | ![服务页 English](docs/screenshots/console-services-en.png) | ![配置](docs/screenshots/console-config-zh.png) |

复现方式：

```bash
java -jar target/middleware-hub-0.1.0.jar --server.port=9081 \
  --mwhub.local-registry-path=scripts/demo/demo-registry.yaml \
  --mwhub.user-registry-path=scripts/demo/.demo-user-registry.yaml \
  --mwhub.db-path=scripts/demo/.demo.db
```

## 快速开始

环境要求：**JDK 17+**、**Maven 3.9+**（Docker 可选，仅在使用 `backend: docker` 时需要）。

```bash
git clone https://github.com/DongZY0617/middleware-hub.git
cd middleware-hub
mvn -B package
java -jar target/middleware-hub-0.1.0.jar
# 浏览器打开 http://127.0.0.1:9080/
```

首次启动时注册表里只有模板：在「注册表」页点 **扫描本机服务**，或把 `registry/middlewares.local.example.yaml` 复制为 `registry/middlewares.local.yaml` 并填写本机路径。该文件已被 `.gitignore` 忽略，不会把个人机器信息提交进仓库。

### Docker

```bash
docker build -t middleware-hub .
docker run --rm -p 127.0.0.1:9080:9080 middleware-hub
```

镜像主要用于预览控制台和纯 Docker 场景。容器里只能控制它够得着的东西：挂载 `/var/run/docker.sock` 与 compose 文件后可管理 `backend: docker` 的服务；`windows-service`、`systemd`、`local-process` 仍需直接运行 jar。发布端口时建议写 `-p 127.0.0.1:9080:9080`，保持仅本机可访问。

## 国际化

界面文案位于 `src/main/resources/static/i18n/zh-CN.json` 与 `en-US.json`，`i18n.js` 是约 60 行、零依赖的运行时。可通过顶栏按钮、`?lang=` 参数或浏览器语言切换。CI 会运行 `node scripts/check-i18n.js` 校验两份词典键与占位符一致。后端返回的 API 与审计消息目前仍为中文，计划在 v0.2 接入。

## 注册表分层

三层按顺序合并，后加载的按 `id` 覆盖前者：

| 层 | 路径 | 是否提交 | 用途 |
|---|---|---|---|
| 内置 | `registry/middlewares.yaml` | 是 | 模板与示例场景 |
| 本机 | `registry/middlewares.local.yaml` | 否 | 你机器上真实的服务 |
| 用户 | `~/.mwhub/user-registry.yaml` | 否 | 页面「登记 descriptor」与场景管理写入 |

三层按 `id` 合并覆盖；场景只是一组 descriptor `id` 的列表，`installed` 是 descriptor 的属性。页面隐藏内置场景时会在用户层写入 `hiddenStacks` 墓碑，不修改仓库自带的 YAML，升级时也不会被覆盖。

## 后端适配器

| backend | 控制方式 | 平台 |
|---|---|---|
| `local-process` | `cmd /c` 或 shell 命令，停止时杀进程树 | 任意 |
| `windows-service` | `sc start/stop/query/queryex` | Windows |
| `systemd` | `systemctl start/stop/is-active`，`journalctl` 取日志 | Linux |
| `docker` | `docker compose up -d / stop / ps / logs` | 装有 Docker 的任意平台 |
| `embedded` | 仅展示状态（如应用内置的 Quartz） | 任意 |

## 文档

从 [docs/README.md](docs/README.md) 开始。设计文档目前为简体中文，欢迎补充英文翻译。

## 安全

默认只监听 `127.0.0.1`、无鉴权、命令只来自本地 descriptor 文件、扫描器只读。对外开放前请阅读 [SECURITY.md](SECURITY.md)。

## 参与贡献

欢迎提交 issue、descriptor 模板、新的后端适配器与翻译，见 [CONTRIBUTING.md](CONTRIBUTING.md)。

## 许可证

[MIT](LICENSE)
