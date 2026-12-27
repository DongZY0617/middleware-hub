# Security Policy

## Threat model

Middleware Hub is a **local developer tool**. It starts and stops middleware processes and services on the machine it runs on, using command templates from local descriptor files.

Design guarantees:

- The HTTP server binds to `127.0.0.1` by default and has no authentication layer; **do not expose it to untrusted networks**. Changing `server.address` is at your own risk.
- Commands executed are those written in local descriptor files (`registry/middlewares.yaml`, `registry/middlewares.local.yaml`, `~/.mwhub/user-registry.yaml`) — never arbitrary commands from an HTTP request body.
- No telemetry, no analytics, no outbound network calls.
- The scanner is read-only: it enumerates services/directories and never modifies, moves or deletes files.

## Reporting a vulnerability

Please open a private security advisory (or email the maintainers listed in the repository profile) instead of filing a public issue. Include reproduction steps, the affected version, and impact. We aim to respond within 72 hours.
