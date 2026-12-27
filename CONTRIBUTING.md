# Contributing to Middleware Hub

Thanks for helping improve Middleware Hub! This project is open source and welcomes issues, descriptor templates, adapter implementations, translations and documentation fixes.

## Ways to contribute

- **Add a middleware descriptor** under `registry/templates/` (or the built-in template list) for a tool you use.
- **Add a backend adapter** (e.g. `podman`, `launchd`, `supervisord`) by implementing `ServiceAdapter` and registering it in `AdapterFactory`.
- **Improve the scanner** for your OS (Windows / macOS / Linux).
- **Translate** the UI or docs. English and Simplified Chinese are the current target languages.
- **Report bugs** with your OS, Java version, descriptor snippet and the relevant log lines from `~/.mwhub/logs/`.

## Development setup

Requirements: JDK 17+, Maven 3.9+ (or use the bundled wrapper once added).

```bash
mvn -o -B package -DskipTests
java -jar target/middleware-hub-0.1.0.jar
# open http://127.0.0.1:9080/
```

Run tests:

```bash
mvn -o test
```

## Ground rules

1. **Never commit machine-specific paths, service names or credentials.** Put personal descriptors in `registry/middlewares.local.yaml` (git-ignored) or `~/.mwhub/user-registry.yaml`.
2. **Keep the backend local-only by default.** `server.address` must stay `127.0.0.1` unless the user opts in explicitly.
3. **Do not add telemetry, analytics or outbound network calls.** The tool must work fully offline.
4. **Follow the design rules in `docs/02-页面设计与视觉方案.md`** (no nested cards, no decorative shadows/gradients, status = icon + word + color, keyboard equivalents for actions).
5. **One logical change per pull request**, with a short description of the problem and the verification performed.

## Commit messages

Use conventional prefixes: `feat:`, `fix:`, `docs:`, `refactor:`, `test:`, `chore:`. Example: `feat(adapter): add systemd backend`.
