# Herrcht — Server

[ English ](#-english) | [ Português ](#-português)

---

## 🇺🇸 English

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
> - Only add web client origins that you and your community explicitly trust (e.g., `HERRCHT_CORS_ALLOWED_ORIGINS=https://herrcht.github.io,https://play.your-realm.example`).

---

### Contributing & Governance (JIT Approach)

We adopt a **Just-In-Time (JIT)** community governance model. As the core is currently under initial development, community standards, contribution guidelines, and governance models will be established collaboratively based on actual demand.

If you are interested in contributing, co-defining governance standards, or building the project from the ground up:
- Open an **Issue** or **Discussion** in this repository.
- Contact the maintainer: `@cosmosurtada`

### License

This project is licensed under the **GNU Affero General Public License v3.0 (AGPL-3.0)** — see the [LICENSE](LICENSE) file for details.

---

## 🇧🇷 Português

### Sobre o Projeto

**Herrcht** é um jogo multiplayer open-source e autohospedado de estratégia e gerenciamento de civilizações, inspirado em clássicos como Ikariam e OGame.

- **Arquitetura:** Estrutura multirepositório desacoplada (backend em Java 25 / Spring Boot no `herrcht-server`, cliente em Flutter/Dart no [`herrcht-client`](https://github.com/herrcht/herrcht-client)).
- **Filosofia:** Autoridade máxima do servidor, instâncias autohospedadas independentes e núcleo open-source sob licença AGPLv3 com suporte a extensores/plugins.

---

### Início Rápido e Implantação

Você pode executar o `herrcht-server` via **Docker** (`ghcr.io/herrcht/herrcht-server`) ou diretamente como um **`.jar` standalone** (requer **Java 25** e **PostgreSQL**).

- **Guia Completo de Implantação e Configuração:** Acesse a [**Wiki do Herrcht Server**](https://github.com/herrcht/herrcht-server/wiki) para modelos de `docker-compose.yml`, configuração do `application.yml`, variáveis de ambiente e proxy reverso.
- **Listagem no Diretório Público:** Para publicar sua instância na lista oficial do cliente, envie um Pull Request para [`herrcht/herrcht-metaserver`](https://github.com/herrcht/herrcht-metaserver).

> **Nota sobre Permissões de Volume (`HERRCHT_DOCS_DIR`):**  
> A imagem Docker oficial executa como usuário não-root (`herrcht`, `UID 1000` / `GID 1000`). Ao mapear um diretório local do host para o contêiner (ex.: `./docs:/app/docs`), garanta que a pasta exista e pertença a `1000:1000` antes de iniciar (`mkdir -p ./docs && sudo chown -R 1000:1000 ./docs`), caso contrário os modelos iniciais `welcome.md`, `motd.md` e `rules.md` não poderão ser criados automaticamente.

---

### Segurança de CORS (Clientes Web)

Por padrão, instâncias Docker do `herrcht-server` liberam requisições via navegador **apenas para o cliente web oficial** configurado em `HERRCHT_CORS_ALLOWED_ORIGINS` (enquanto clientes Desktop e Mobile nativos não sofrem restrição de CORS).

> **Aviso de Segurança:**
> - **Nunca configure `HERRCHT_CORS_ALLOWED_ORIGINS=*`**. Como a sessão do jogador trafega via cabeçalho `X-Auth-Token`, liberar `*` permite que qualquer site malicioso na internet realize requisições autenticadas em nome de um jogador logado.
> - Adicione somente domínios de clientes web em que você e sua comunidade confiam explicitamente (ex.: `HERRCHT_CORS_ALLOWED_ORIGINS=https://herrcht.github.io,https://play.your-realm.example`).

---

### Contribuição & Governança (Abordagem JIT)

Adotamos uma governança de comunidade **Just-In-Time (JIT)**. Como o núcleo está na fase inicial de desenvolvimento, padrões de comunidade, guias de contribuição e modelos de governança serão definidos colaborativamente conforme a demanda surgir.

Se você tem interesse em contribuir, ajudar a estruturar as diretrizes da comunidade ou construir o projeto desde a base:
- Abra uma **Issue** ou **Discussion** neste repositório.
- Entre em contato com a mantenedora: `@cosmosurtada`

### Licença

Este projeto está licenciado sob a **GNU Affero General Public License v3.0 (AGPL-3.0)** — consulte o arquivo [LICENSE](LICENSE) para mais detalhes.