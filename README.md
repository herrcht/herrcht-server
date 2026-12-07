# Herrcht — Server / Client

[ English ] | [ Português ]

---

## 🇺🇸 English

### About the Project
**Herrcht** is an open-source, self-hosted multiplayer strategy and civilization management game inspired by titles like Ikariam and OGame. 

* **Architecture:** Decoupled multi-repository setup (Java/Spring Boot backend, Flutter/Dart client).
* **Philosophy:** Server-authoritative rules, independent self-hosted instances, and AGPLv3 open-source core with extensible plugin support.

### Contributing & Governance (JIT Approach)
We adopt a **Just-In-Time (JIT)** community governance model. As the core is currently under initial development, community standards, contribution guidelines, and governance models will be established collaboratively based on actual demand.

If you are interested in contributing, co-defining governance standards, or building the project from the ground up:
* Open an **Issue** or **Discussion** in this repository.
* Contact the maintainer: `@cosmosurtada`

## CORS Security (Web Clients)

By default, Docker instances of `herrcht-server` allow browser-based requests **only from the official web client** configured in `HERRCHT_CORS_ALLOWED_ORIGINS` (native Desktop and Mobile clients are not subject to browser CORS restrictions).

> **Security Warning:**
> - **Never set `HERRCHT_CORS_ALLOWED_ORIGINS=*`**. Because player sessions are authenticated via the `X-Auth-Token` header, allowing `*` enables any malicious website on the internet to perform authenticated requests on behalf of a logged-in player.
> - Only add web client origins that you and your community explicitly trust (e.g., `HERRCHT_CORS_ALLOWED_ORIGINS=https://herrcht.github.io,https://play.your-realm.example`).
---

## 🇧🇷 Português

### Sobre o Projeto
**Herrcht** é um jogo multiplayer open-source e autohospedado de estratégia e gerenciamento de civilizações, inspirado em clássicos como Ikariam e OGame.

* **Arquitetura:** Estrutura multirepositório desacoplada (backend em Java/Spring Boot, cliente em Flutter/Dart).
* **Filosofia:** Autoridade máxima do servidor, instâncias autohospedadas independentes e núcleo open-source sob licença AGPLv3 com suporte a extensores/plugins.

### Contribuição & Governança (Abordagem JIT)
Adotamos uma governança de comunidade **Just-In-Time (JIT)**. Como o núcleo está na fase inicial de desenvolvimento, padrões de comunidade, guias de contribuição e modelos de governança serão definidos colaborativamente conforme a demanda surgir.

Se você tem interesse em contribuir, ajudar a estruturar as diretrizes da comunidade ou construir o projeto desde a base:
* Abra uma **Issue** ou **Discussion** neste repositório.
* Entre em contato com a mantenedora: `@cosmosurtada`

## Segurança de CORS (Clientes Web)

Por padrão, instâncias Docker do `herrcht-server` liberam requisições via navegador **apenas para o cliente web oficial** configurado em `HERRCHT_CORS_ALLOWED_ORIGINS` (enquanto clientes Desktop e Mobile nativos não sofrem restrição de CORS).

> **Aviso de Segurança:**
> - **Nunca configure `HERRCHT_CORS_ALLOWED_ORIGINS=*`**. Como a sessão do jogador trafega via cabeçalho `X-Auth-Token`, liberar `*` permite que qualquer site malicioso na internet realize requisições autenticadas em nome de um jogador logado.
> - Adicione somente domínios de clientes web em que você e sua comunidade confiam explicitamente (ex.: `HERRCHT_CORS_ALLOWED_ORIGINS=https://herrcht.github.io,https://play.your-realm.example`).
