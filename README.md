# Middleware Hub

**A local console for the middleware that Java developers start every day — MySQL, Redis, Kafka, Nacos, Seata, XXL-JOB, Elasticsearch, Nginx, Tomcat and friends.**

Middleware Hub does not install anything and does not touch production. It describes the services already on your machine with small YAML descriptors, starts and stops them in dependency order, waits for real health probes instead of `sleep`, and gives you one calm, keyboard-first console instead of ten scattered folders and batch scripts.

> 中文文档见 [README.zh-CN.md](README.zh-CN.md)。

## Why

- Services are scattered across drives with their own scripts, ports and configs.
- Start order matters (MySQL → Nacos → Seata), and port collisions are discovered too late.
- "Is it actually ready?" is usually guessed by sleeping a few seconds.
- Logs live in ten different windows; console URLs live in bookmarks.
- Kafka and Elasticsearch eat memory when you are not using them.

## Features (v0.1)

- **Descriptor registry** — shipped cross-platform templates + machine-local overrides + UI-added descriptors.
- **Dependency-aware orchestration** — topological sort with cycle detection, start in order, stop in reverse, abort downstream on failure.
- **Real health probes** — `tcp`, `http` (status + body match), `cli` (exit code + output match).
- **Port pre-check** — before starting, reports which PID already owns the port.
- **Pluggable backends** — `local-process`, `windows-service`, `systemd`, `docker` (Compose), `embedded` (status only).
- **Live console** — SSE-driven state, per-service log tail, operation blocks with command/duration/output, audit timeline persisted in SQLite.
- **Config generation** — per-stack `application-local.yml` snippet from registry ports and templates.
- **Read-only local scan** — discovers installed middleware services, binaries on `PATH` and install directories.
- **Local only by default** — binds `127.0.0.1`, no telemetry, no outbound calls, works offline.

## Quick start

Requirements: **JDK 17+**, **Maven 3.9+** (Docker optional, only if you use `backend: docker`).

```bash
git clone <repo-url> middleware-hub
cd middleware-hub
mvn -B package -DskipTests
java -jar target/middleware-hub-0.1.0.jar
# open http://127.0.0.1:9080/
```

First run: the registry contains only templates. Click **扫描本机服务** in the Registry page, or copy `registry/middlewares.local.example.yaml` to `registry/middlewares.local.yaml` and fill in your paths. `middlewares.local.yaml` is git-ignored so your machine details never reach a commit.

## Descriptor

```yaml
id: redis-local
name: Redis
category: cache
version: "7.2"
backend: windows-service        # local-process | windows-service | systemd | docker | embedded
installed: true
serviceName: Redis
port: 6379
home: C:/tools/redis
start: "sc start Redis"
stop: "sc stop Redis"
healthCheck:
  type: cli                     # tcp | http | cli | host-application
  command: "redis-cli -h 127.0.0.1 -p 6379 ping"
  expect: PONG
dependsOn: []
configTemplate: |
  spring.data.redis.host: 127.0.0.1
  spring.data.redis.port: 6379
```

Three registry layers are merged in order (later wins by `id`):

| Layer | Path | Committed? | Purpose |
|---|---|---|---|
| Shipped | `registry/middlewares.yaml` | yes | templates and example stacks |
| Local | `registry/middlewares.local.yaml` | no (git-ignored) | your machine's real services |
| User | `~/.mwhub/user-registry.yaml` | no | descriptors added from the UI |

## Backends

| backend | Control mechanism | Platform |
|---|---|---|
| `local-process` | `cmd /c` / shell command, process tree killed on stop | any |
| `windows-service` | `sc start/stop/query/queryex` | Windows |
| `systemd` | `systemctl start/stop/is-active`, `journalctl` for logs | Linux |
| `docker` | `docker compose up -d / stop / ps / logs` | any with Docker |
| `embedded` | status only (library inside your app, e.g. Quartz) | any |

## REST API

| Method | Path | Description |
|---|---|---|
| GET | `/api/state` | services, runtime status, stacks, metrics |
| GET | `/api/events` | SSE stream of state and orchestration events |
| POST | `/api/services/{id}/start` / `stop` | single service |
| POST | `/api/stacks/{id}/up` / `down` | orchestrate a stack |
| GET | `/api/stacks/{id}/config` | generated YAML snippet |
| GET | `/api/stacks/{id}/topology` | topological order + cycle check |
| GET | `/api/services/{id}/logs?tail=80` | log tail |
| GET | `/api/blocks`, `/api/audit` | operation blocks and audit log |
| GET | `/api/scan` | read-only local scan |
| POST | `/api/registry` | add a descriptor |

## Configuration

See `src/main/resources/application.yml`. Override with `--mwhub.registry-path=...`, `--server.port=...`, etc. Data lives in `~/.mwhub/` (`mwhub.db`, `logs/`, `user-registry.yaml`).

## Security

Local tool by design: `127.0.0.1` only, no auth, commands come from local descriptor files only, scanner is read-only. Read [SECURITY.md](SECURITY.md) before exposing it.

## Documentation

Start at [docs/README.md](docs/README.md). Design docs are currently written in Simplified Chinese; English translations are welcome.

## Contributing

Issues, descriptor templates, adapters for other backends and translations are welcome — see [CONTRIBUTING.md](CONTRIBUTING.md).

## License

[MIT](LICENSE)
