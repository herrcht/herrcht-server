# Herrcht — Server

[ English ] | [ Português ]

---

## 🇺🇸 English

### About the Project
**Herrcht** is an open-source, self-hosted multiplayer strategy and civilization management game inspired by titles like Ikariam and OGame.

- **Architecture:** Decoupled multi-repository setup (Java 25 / Spring Boot backend, Flutter/Dart client).
- **Philosophy:** Server-authoritative rules, independent self-hosted instances, and AGPLv3 open-source core with extensible plugin support.

---

### Quick Start & Deployment

#### Option 1: Docker Compose (Recommended)
Run both PostgreSQL and the official server image from GitHub Container Registry:

```yaml
services:
  postgres:
    image: postgres:17-alpine
    container_name: herrcht-postgres
    restart: unless-stopped
    environment:
      POSTGRES_DB: herrcht
      POSTGRES_USER: herrcht
      POSTGRES_PASSWORD: change_me_in_prod
    volumes:
      - herrcht_pgdata:/var/lib/postgresql/data
    healthcheck:
      test: ["CMD-SHELL", "pg_isready -U herrcht -d herrcht"]
      interval: 5s
      timeout: 5s
      retries: 10

  server:
    image: ghcr.io/herrcht/herrcht-server:latest
    container_name: herrcht-server
    restart: unless-stopped
    depends_on:
      postgres:
        condition: service_healthy
    ports:
      - "8080:8080"
    environment:
      SPRING_DATASOURCE_URL: jdbc:postgresql://postgres:5432/herrcht
      SPRING_DATASOURCE_USERNAME: herrcht
      SPRING_DATASOURCE_PASSWORD: change_me_in_prod
      HERRCHT_SERVER_NAME: "Herrcht Official Realm"
      HERRCHT_SERVER_REGISTRATION_ENABLED: "true"
      HERRCHT_SERVER_DOCS_DIR: /app/docs
      HERRCHT_SESSION_STORE: jdbc
      HERRCHT_CORS_ALLOWED_ORIGINS: https://herrcht.github.io
    volumes:
      - herrcht_docs:/app/docs

volumes:
  herrcht_pgdata:
  herrcht_docs:

```

Start the instance:

```bash
docker compose up -d

```

#### Option 2: Standalone `.jar` Execution (Bare Metal / VPS)

1. **Requirements:** **Java 25 (JRE/JDK)** and a running **PostgreSQL** database (or H2 for quick local testing).
2. Download the latest `herrcht-server-<version>.jar` from the [Releases](https://github.com/herrcht/herrcht-server/releases) page.
3. Create an `application.yml` file in the **same directory** as the `.jar` file (Spring Boot automatically loads `./application.yml` to override default settings):

```yaml
spring:
  profiles:
    active: docker
  datasource:
    url: jdbc:postgresql://localhost:5432/herrcht
    username: herrcht
    password: change_me_in_prod
    driver-class-name: org.postgresql.Driver

server:
  port: 8080

herrcht:
  session:
    store: jdbc
  cors:
    allowed-origins:
      - "https://herrcht.github.io"
  server:
    name: "My Herrcht Realm"
    registration-enabled: true
    docs-dir: "./config/docs"
    links:
      homepage-url: ""
      terms-of-service-url: ""
      code-of-conduct-url: ""
    rate-limit:
      enabled: true
      ping-requests-per-minute: 30
      auth-requests-per-minute: 10

```

4. Run the server:

```bash
java -jar herrcht-server-0.1.0.jar

```

> **Note:** On first startup, the server automatically extracts default `welcome.md`, `motd.md`, and `rules.md` templates into `herrcht.server.docs-dir` if they do not exist yet.

---

### Configuration Reference

All parameters can be set in `application.yml` or overridden via environment variables.

| YAML Property | Environment Variable | Default | Description |
| --- | --- | --- | --- |
| `spring.profiles.active` | `SPRING_PROFILES_ACTIVE` | `dev` (`docker` in container) | Active Spring profile. `dev` uses an embedded file-based H2 database; `docker` uses PostgreSQL and disables the H2 console. |
| `spring.datasource.url` | `SPRING_DATASOURCE_URL` | `jdbc:postgresql://localhost:5432/herrcht` | JDBC connection URL for the database. |
| `spring.datasource.username` | `SPRING_DATASOURCE_USERNAME` | `herrcht` | Database username. |
| `spring.datasource.password` | `SPRING_DATASOURCE_PASSWORD` | `herrcht_secret` | Database password. |
| `server.port` | `SERVER_PORT` | `8080` | HTTP port exposed by the server. |
| `herrcht.session.store` | `HERRCHT_SESSION_STORE` | `jdbc` | HTTP session backend. Use `jdbc` (stores sessions in PostgreSQL/H2) or `redis`. |
| `spring.data.redis.host` | `SPRING_DATA_REDIS_HOST` | `localhost` | Redis host (only used when `herrcht.session.store=redis`). |
| `spring.data.redis.port` | `SPRING_DATA_REDIS_PORT` | `6379` | Redis port. |
| `spring.data.redis.password` | `SPRING_DATA_REDIS_PASSWORD` | *(empty)* | Redis password (if required). |
| `herrcht.cors.allowed-origins` | `HERRCHT_CORS_ALLOWED_ORIGINS` | `https://herrcht.github.io` | Comma-separated list of browser origins allowed to access the API. |
| `herrcht.server.name` | `HERRCHT_SERVER_NAME` | `Herrcht Instance` | Public realm name displayed in the client server list. |
| `herrcht.server.registration-enabled` | `HERRCHT_REGISTRATION_ENABLED` | `true` | Enables (`true`) or closes (`false`) new player account registrations. |
| `herrcht.server.docs-dir` | `HERRCHT_DOCS_DIR` | `./config/docs` | Directory containing external Markdown files (`welcome.md`, `motd.md`, `rules.md`). |
| `herrcht.server.links.homepage-url` | `HERRCHT_LINK_HOMEPAGE` | *(empty)* | External URL for the realm's website/community hub. |
| `herrcht.server.links.terms-of-service-url` | `HERRCHT_LINK_TOS` | *(empty)* | External URL for the server's Terms of Service. |
| `herrcht.server.links.code-of-conduct-url` | `HERRCHT_LINK_COC` | *(empty)* | External URL for the server's Code of Conduct. |
| `herrcht.server.rate-limit.enabled` | `HERRCHT_RATE_LIMIT_ENABLED` | `true` | Enables or disables in-memory IP rate limiting. |
| `herrcht.server.rate-limit.ping-requests-per-minute` | `HERRCHT_RATE_LIMIT_PING` | `30` | Maximum `/api/v1/ping` requests per minute per IP. |
| `herrcht.server.rate-limit.auth-requests-per-minute` | `HERRCHT_RATE_LIMIT_AUTH` | `10` | Maximum authentication requests per minute per IP. |

---

### CORS Security (Web Clients)

By default, Docker instances of `herrcht-server` allow browser-based requests **only from the official web client** configured in `HERRCHT_CORS_ALLOWED_ORIGINS` (native Desktop and Mobile clients are not subject to browser CORS restrictions).

> **Security Warning:**
> * **Never set `HERRCHT_CORS_ALLOWED_ORIGINS=***`. Because player sessions are authenticated via the `X-Auth-Token` header, allowing `*` enables any malicious website on the internet to perform authenticated requests on behalf of a logged-in player.
> * Only add web client origins that you and your community explicitly trust (e.g., `HERRCHT_CORS_ALLOWED_ORIGINS=https://herrcht.github.io,https://play.your-realm.example`).
> 
> 

---

### Contributing & Governance (JIT Approach)

We adopt a **Just-In-Time (JIT)** community governance model. As the core is currently under initial development, community standards, contribution guidelines, and governance models will be established collaboratively based on actual demand.

If you are interested in contributing, co-defining governance standards, or building the project from the ground up:

* Open an **Issue** or **Discussion** in this repository.
* Contact the maintainer: `@cosmosurtada`

---

## 🇧🇷 Português

### Sobre o Projeto

**Herrcht** é um jogo multiplayer open-source e autohospedado de estratégia e gerenciamento de civilizações, inspirado em clássicos como Ikariam e OGame.

* **Arquitetura:** Estrutura multirepositório desacoplada (backend em Java 25 / Spring Boot, cliente em Flutter/Dart).
* **Filosofia:** Autoridade máxima do servidor, instâncias autohospedadas independentes e núcleo open-source sob licença AGPLv3 com suporte a extensores/plugins.

---

### Início Rápido e Implantação

#### Opção 1: Docker Compose (Recomendado)

Sobe o PostgreSQL e a imagem oficial do servidor publicada no GitHub Container Registry:

```yaml
services:
  postgres:
    image: postgres:17-alpine
    container_name: herrcht-postgres
    restart: unless-stopped
    environment:
      POSTGRES_DB: herrcht
      POSTGRES_USER: herrcht
      POSTGRES_PASSWORD: change_me_in_prod
    volumes:
      - herrcht_pgdata:/var/lib/postgresql/data
    healthcheck:
      test: ["CMD-SHELL", "pg_isready -U herrcht -d herrcht"]
      interval: 5s
      timeout: 5s
      retries: 10

  server:
    image: ghcr.io/herrcht/herrcht-server:latest
    container_name: herrcht-server
    restart: unless-stopped
    depends_on:
      postgres:
        condition: service_healthy
    ports:
      - "8080:8080"
    environment:
      SPRING_DATASOURCE_URL: jdbc:postgresql://postgres:5432/herrcht
      SPRING_DATASOURCE_USERNAME: herrcht
      SPRING_DATASOURCE_PASSWORD: change_me_in_prod
      HERRCHT_SERVER_NAME: "Herrcht Official Realm"
      HERRCHT_SERVER_REGISTRATION_ENABLED: "true"
      HERRCHT_SERVER_DOCS_DIR: /app/docs
      HERRCHT_SESSION_STORE: jdbc
      HERRCHT_CORS_ALLOWED_ORIGINS: https://herrcht.github.io
    volumes:
      - herrcht_docs:/app/docs

volumes:
  herrcht_pgdata:
  herrcht_docs:

```

Inicie a instância:

```bash
docker compose up -d

```

#### Opção 2: Execução Direta via `.jar` (VPS / Bare Metal)

1. **Requisitos:** **Java 25 (JRE/JDK)** e um banco **PostgreSQL** em execução (ou H2 em arquivo para testes rápidos).
2. Baixe o arquivo `herrcht-server-<versao>.jar` mais recente na página de [Releases](https://github.com/herrcht/herrcht-server/releases).
3. Crie um arquivo `application.yml` no **mesmo diretório** do `.jar` (o Spring Boot carrega `./application.yml` automaticamente e sobrescreve as configurações internas):

```yaml
spring:
  profiles:
    active: docker
  datasource:
    url: jdbc:postgresql://localhost:5432/herrcht
    username: herrcht
    password: change_me_in_prod
    driver-class-name: org.postgresql.Driver

server:
  port: 8080

herrcht:
  session:
    store: jdbc
  cors:
    allowed-origins:
      - "https://herrcht.github.io"
  server:
    name: "Meu Reino Herrcht"
    registration-enabled: true
    docs-dir: "./config/docs"
    links:
      homepage-url: ""
      terms-of-service-url: ""
      code-of-conduct-url: ""
    rate-limit:
      enabled: true
      ping-requests-per-minute: 30
      auth-requests-per-minute: 10

```

4. Execute o servidor:

```bash
java -jar herrcht-server-0.1.0.jar

```

> **Nota:** Na primeira inicialização, o servidor extrai automaticamente os modelos padrão `welcome.md`, `motd.md` e `rules.md` para o diretório definido em `herrcht.server.docs-dir`, caso ainda não existam.

---

### Referência de Configuração

Todos os parâmetros podem ser configurados via `application.yml` ou sobrescritos por variáveis de ambiente.

| Propriedade YAML | Variável de Ambiente | Padrão | Descrição |
| --- | --- | --- | --- |
| `spring.profiles.active` | `SPRING_PROFILES_ACTIVE` | `dev` (`docker` no container) | Perfil ativo do Spring. `dev` usa banco H2 local em arquivo; `docker` ativa PostgreSQL e desabilita o console H2. |
| `spring.datasource.url` | `SPRING_DATASOURCE_URL` | `jdbc:postgresql://localhost:5432/herrcht` | URL de conexão JDBC do banco de dados. |
| `spring.datasource.username` | `SPRING_DATASOURCE_USERNAME` | `herrcht` | Usuário do banco de dados. |
| `spring.datasource.password` | `SPRING_DATASOURCE_PASSWORD` | `herrcht_secret` | Senha do banco de dados. |
| `server.port` | `SERVER_PORT` | `8080` | Porta HTTP exposta pelo servidor. |
| `herrcht.session.store` | `HERRCHT_SESSION_STORE` | `jdbc` | Armazenamento de sessões HTTP. Use `jdbc` (salva no PostgreSQL/H2) ou `redis`. |
| `spring.data.redis.host` | `SPRING_DATA_REDIS_HOST` | `localhost` | Endereço do Redis (usado apenas quando `herrcht.session.store=redis`). |
| `spring.data.redis.port` | `SPRING_DATA_REDIS_PORT` | `6379` | Porta do Redis. |
| `spring.data.redis.password` | `SPRING_DATA_REDIS_PASSWORD` | *(vazio)* | Senha do Redis (se houver). |
| `herrcht.cors.allowed-origins` | `HERRCHT_CORS_ALLOWED_ORIGINS` | `https://herrcht.github.io` | Lista de origens web (separadas por vírgula) autorizadas a acessar a API via navegador. |
| `herrcht.server.name` | `HERRCHT_SERVER_NAME` | `Herrcht Instance` | Nome público da instância exibido na lista de servidores do cliente. |
| `herrcht.server.registration-enabled` | `HERRCHT_REGISTRATION_ENABLED` | `true` | Habilita (`true`) ou bloqueia (`false`) o cadastro de novas contas no servidor. |
| `herrcht.server.docs-dir` | `HERRCHT_DOCS_DIR` | `./config/docs` | Diretório onde ficam os arquivos Markdown externos (`welcome.md`, `motd.md`, `rules.md`). |
| `herrcht.server.links.homepage-url` | `HERRCHT_LINK_HOMEPAGE` | *(vazio)* | Link externo para o site ou comunidade do servidor. |
| `herrcht.server.links.terms-of-service-url` | `HERRCHT_LINK_TOS` | *(vazio)* | Link externo para os Termos de Serviço do servidor. |
| `herrcht.server.links.code-of-conduct-url` | `HERRCHT_LINK_COC` | *(vazio)* | Link externo para o Código de Conduta do servidor. |
| `herrcht.server.rate-limit.enabled` | `HERRCHT_RATE_LIMIT_ENABLED` | `true` | Ativa ou desativa o limite de requisições por IP em memória. |
| `herrcht.server.rate-limit.ping-requests-per-minute` | `HERRCHT_RATE_LIMIT_PING` | `30` | Máximo de requisições por minuto por IP no endpoint `/api/v1/ping`. |
| `herrcht.server.rate-limit.auth-requests-per-minute` | `HERRCHT_RATE_LIMIT_AUTH` | `10` | Máximo de requisições de autenticação por minuto por IP. |

---

### Segurança de CORS (Clientes Web)

Por padrão, instâncias Docker do `herrcht-server` liberam requisições via navegador **apenas para o cliente web oficial** configurado em `HERRCHT_CORS_ALLOWED_ORIGINS` (enquanto clientes Desktop e Mobile nativos não sofrem restrição de CORS).

> **Aviso de Segurança:**
> * **Nunca configure `HERRCHT_CORS_ALLOWED_ORIGINS=***`. Como a sessão do jogador trafega via cabeçalho `X-Auth-Token`, liberar `*` permite que qualquer site malicioso na internet realize requisições autenticadas em nome de um jogador logado.
> * Adicione somente domínios de clientes web em que você e sua comunidade confiam explicitamente (ex.: `HERRCHT_CORS_ALLOWED_ORIGINS=https://herrcht.github.io,https://play.your-realm.example`).
> 
> 

---

### Contribuição & Governança (Abordagem JIT)
[https://herrcht.github.io](
Adotamos uma governança de comunidade **Just-In-Time (JIT)**. Como o núcleo está na fase inicial de desenvolvimento, padrões de comunidade, guias de contribuição e modelos de governança serão definidos colaborativamente conforme a demanda surgir.

Se você tem interesse em contribuir, ajudar a estruturar as diretrizes da comunidade ou construir o projeto desde a base:

* Abra uma **Issue** ou **Discussion** neste repositório.
* Entre em contato com a mantenedora: `@cosmosurtada`