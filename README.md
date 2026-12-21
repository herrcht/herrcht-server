# Herrcht — Server

### About the Project
**Herrcht** is an open-source, self-hosted multiplayer strategy and civilization management game inspired by titles like Ikariam and OGame.

- **Architecture:** Decoupled multi-repository setup (Java 25 / Spring Boot backend at `herrcht-server`, Flutter/Dart client at [`herrcht-client`](https://github.com/herrcht/herrcht-client)).
- **Philosophy:** Server-authoritative rules, independent self-hosted instances, and an AGPLv3 open-source core with extensible plugin support.

---

### Quick Start & Deployment

You can run `herrcht-server` either via **Docker** (`ghcr.io/herrcht/herrcht-server`) or directly as a **standalone `.jar`** (requires **Java 25** and **PostgreSQL**).

- **Full Deployment & Configuration Guide:** See the [**Herrcht Server Wiki**](https://github.com/herrcht/herrcht-server/wiki) for `docker-compose.yml` templates, `application.yml` setup, environment variables, and reverse proxy instructions.
- **Public Server Listing:** To list your instance in the official client directory, submit a Pull Request to [`herrcht/herrcht-metaserver`](https://github.com/herrcht/herrcht-metaserver).

> **Volume Permissions Note (`HERRCHT_DOCS_DIR`):**  
> The official Docker image runs as a non-root user (`herrcht`, `UID 1000` / `GID 1000`). When bind-mounting a host directory into the container (e.g., `./docs:/app/docs`), ensure the directory exists and is owned by `1000:1000` before starting (`mkdir -p ./docs && sudo chown -R 1000:1000 ./docs`), otherwise the initial `welcome.md`, `motd.md`, and `rules.md` templates cannot be generated automatically.

---

### CORS Security (Web Clients)

By default, Docker instances of `herrcht-server` allow browser-based requests **only from the official web client** configured in `HERRCHT_CORS_ALLOWED_ORIGINS` (native Desktop and Mobile clients are not subject to browser CORS restrictions).

> **Security Warning:**
> - **Never set `HERRCHT_CORS_ALLOWED_ORIGINS=*`**. Because player sessions are authenticated via the `X-Auth-Token` header, allowing `*` enables any malicious website on the internet to perform authenticated requests on behalf of a logged-in player.
> - Only add web client origins that you and your community explicitly trust (e.g., `HERRCHT_CORS_ALLOWED_ORIGINS=https://herrcht-client.github.io,https://play.your-realm.example`).

---

### Community Standards & Governance

Please read our [Code of Conduct](CODE_OF_CONDUCT.md) before participating in this repository.

We adopt a **Just-In-Time (JIT)** community governance model. As the core is currently under initial development, contribution guidelines and governance models will be established collaboratively based on actual demand.

If you are interested in contributing, co-defining governance standards, or building the project from the ground up:
- Open an **Issue** or **Discussion** in this repository.
- Contact the maintainer: `@cosmosurtada`

### License

This project is licensed under the **GNU Affero General Public License v3.0 (AGPL-3.0)** — see the [LICENSE](LICENSE) file for details.