# Logging & Observability Guide (`herrcht`)

O servidor `herrcht` utiliza **Logback** com roteamento assíncrono e formatação JSON estruturada (`logstash-logback-encoder`) para separar automaticamente os fluxos operacionais, de auditoria de segurança/moderação e de chat em tempo real.

Essa arquitetura permite retenção granular em disco (alinhada a boas práticas de privacidade como LGPD/GDPR) e integração direta (*plug-and-play*) com coletores como **Grafana Loki** e **ELK Stack (Elasticsearch + Filebeat/Logstash)**.

---

## 1. Arquitetura e Separação dos Arquivos de Log

Quando executado fora do perfil `test`, o servidor grava os logs no diretório definido por `HERRCHT_LOG_DIR` (padrão: `./logs`), divididos em **4 streams independentes**:

| Arquivo Ativo | Arquivo Rotacionado (Compactado) | Stream (`stream`) | Conteúdo Capturado | Retenção | Limite Total |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `application.log` | `archive/application.YYYY-MM-DD.i.log.gz` | `application` | Logs gerais da aplicação (`INFO`+), inicialização, ticks e diagnóstico. | **14 dias** | `500 MB` |
| `security-moderation.log` | `archive/security-moderation.YYYY-MM-DD.i.log.gz` | `security_moderation` | Eventos de autenticação (`Security event`), bloqueios de segurança (`Security audit`), ações do `AdminShell`, auditoria de moderação (`Moderation audit`) e auditoria de mensageria (`Messaging audit`). | **90 dias** | `1 GB` |
| `chat.log` | `archive/chat.YYYY-MM-DD.i.log.gz` | `chat` | Mensagens efêmeras enviadas nos canais de chat em tempo real (`Chat audit`), quando `herrcht.server.messaging.chat.log-messages=true`. | **30 dias** | `1 GB` |
| `error.log` | `archive/error.YYYY-MM-DD.i.log.gz` | `error` | Exclusivamente exceções e falhas críticas de nível `ERROR`. | **30 dias** | `250 MB` |

> **Nota de Desempenho:** Os appenders `application.log`, `security-moderation.log` e `chat.log` são encapsulados por `AsyncAppender` com filas em memória (`queueSize` de 1024 a 4096 eventos), garantindo que operações de I/O em disco nunca bloqueiem as threads HTTP ou WebSocket do jogo.

---

## 2. Variáveis de Ambiente

Configure o comportamento dos logs através das seguintes variáveis de ambiente (ou no seu `.env` / `docker-compose.yml`):

| Variável | Padrão | Valores Aceitos | Descrição |
| :--- | :--- | :--- | :--- |
| `HERRCHT_LOG_DIR` | `./logs` | Caminho de diretório | Diretório base onde os arquivos `.log` e a subpasta `archive/` serão gravados. |
| `HERRCHT_LOG_FORMAT` | `text` | `text`, `json` | Define o formato da saída padrão (`STDOUT` / Console). Use `text` no desenvolvimento local e `json` em containers Docker/Kubernetes. Os arquivos em `HERRCHT_LOG_DIR` sempre são gravados em JSON estruturado (NDJSON). |

### Configurações de Log no `application.yml`
O registro de mensagens efêmeras de chat pode ser habilitado ou desabilitado sem reiniciar a infraestrutura de observabilidade:

```yaml
herrcht:
  server:
    messaging:
      chat:
        enabled: true
        max-message-length: 500
        log-messages: true # Controla a emissão de eventos "Chat audit" para chat.log
```

---

## 3. Padrões de Eventos de Auditoria

Para facilitar alertas e consultas em ferramentas de observabilidade, os módulos do servidor emitem mensagens padronizadas com chave-valor:

* **Segurança & Autenticação (`stream="security_moderation"`):**
  * `Security event [ACCOUNT_CREATED]: userId=..., nickname=..., email=..., ip=...`
  * `Security event [LOGIN_SUCCESS]: userId=..., email=..., ip=...`
  * `Security audit [AUTHENTICATION_REQUIRED]: method=..., path=..., remoteAddr=...`
  * `Security audit [ACCESS_DENIED]: actor=..., method=..., path=..., remoteAddr=...`
  * `Security audit [RATE_LIMIT_EXCEEDED]: method=..., path=..., ip=..., limit=...`
* **Moderação (`stream="security_moderation"`):**
  * `Moderation audit [REPORT_CREATED]: reportId=..., reporterId=..., targetUserId=..., category=...`
  * `Moderation audit [REPORT_REVIEWED]: reportId=..., moderatorId=..., status=...`
  * `Moderation audit [SANCTION_ISSUED]: sanctionId=..., targetUserId=..., issuedBy=..., type=..., expiresAt=...`
  * `Moderation audit [SANCTION_REVOKED]: sanctionId=..., targetUserId=..., revokedBy=...`
* **Mensageria & Apelações (`stream="security_moderation"`):**
  * `Messaging audit [DIRECT_THREAD_CREATED]: threadId=..., senderId=..., recipientId=...`
  * `Messaging audit [MODERATION_APPEAL_OPENED]: threadId=..., playerId=..., sanctionId=...`
  * `Messaging audit [MODERATION_APPEAL_REPLIED]: threadId=..., moderatorId=...`
  * `Messaging audit [MODERATION_APPEAL_CLOSED]: threadId=..., moderatorId=...`
* **Chat em Tempo Real (`stream="chat"`):**
  * `Chat audit [GLOBAL]: userId=..., nickname=..., message=...`

---

## 4. Integração com Grafana Loki (Promtail / Grafana Alloy)

Como os arquivos `.log` são gravados em **NDJSON** (uma linha JSON por evento) com o campo `"stream"`, o Promtail consegue extrair labels automaticamente sem expressões regulares complexas.

### Exemplo de `promtail-config.yaml`

```yaml
server:
  http_listen_port: 9080

positions:
  filename: /tmp/positions.yaml

clients:
  - url: http://loki:3100/loki/api/v1/push

scrape_configs:
  - job_name: herrcht-server
    static_configs:
      - targets: [localhost]
        labels:
          job: herrcht
          __path__: /var/log/herrcht/*.log
    pipeline_stages:
      - json:
          expressions:
            timestamp: "@timestamp"
            level: level
            stream: stream
            logger: logger_name
            message: message
      - timestamp:
          source: timestamp
          format: RFC3339Nano
      - labels:
          level:
          stream:
```

### Consultas LogQL Úteis no Grafana
* **Toda a auditoria de moderação e segurança:**
  ```logql
  {job="herrcht", stream="security_moderation"}
  ```
* **Apenas sanções aplicadas ou revogadas:**
  ```logql
  {job="herrcht", stream="security_moderation"} |= "Moderation audit [SANCTION_"
  ```
* **Histórico do canal GLOBAL de chat:**
  ```logql
  {job="herrcht", stream="chat"} |= "Chat audit [GLOBAL]"
  ```
* **Alertas de Rate Limit ou tentativas de acesso negadas:**
  ```logql
  {job="herrcht", stream="security_moderation"} |= "Security audit"
  ```

---

## 5. Integração com ELK Stack (Filebeat + Elasticsearch + Kibana)

Para ambientes que utilizam Elasticsearch, o **Filebeat** pode ler diretamente os arquivos JSON e rotear cada stream para um índice diário dedicado (`herrcht-security_moderation-YYYY.MM.dd`, `herrcht-chat-YYYY.MM.dd`, etc.), permitindo aplicar políticas de ciclo de vida (**ILM - Index Lifecycle Management**) distintas no Elasticsearch.

### Exemplo de `filebeat.yml`

```yaml
filebeat.inputs:
  - type: filestream
    id: herrcht-json-logs
    paths:
      - /var/log/herrcht/*.log
    parsers:
      - ndjson:
          keys_under_root: true
          overwrite_keys: true
          add_error_key: true
          message_key: message

processors:
  - add_host_metadata:
      when.not.contains.tags: forwarded

output.elasticsearch:
  hosts: ["http://elasticsearch:9200"]
  index: "herrcht-%{[stream]:application}-%{+yyyy.MM.dd}"

setup.ilm.enabled: false
setup.template.name: "herrcht"
setup.template.pattern: "herrcht-*"
```

---

## 6. Exemplo de Volume Docker Compose

Ao implantar via Docker Compose, monte o diretório de logs em um volume compartilhado entre o container `herrcht` e o agente coletor (Promtail ou Filebeat):

```yaml
services:
  herrcht:
    image: ghcr.io/herrcht/herrcht-server:latest
    environment:
      HERRCHT_LOG_DIR: /var/log/herrcht
      HERRCHT_LOG_FORMAT: json
    volumes:
      - herrcht_logs:/var/log/herrcht

  promtail:
    image: grafana/promtail:latest
    volumes:
      - herrcht_logs:/var/log/herrcht:ro
      - ./config/observability/promtail-config.yaml:/etc/promtail/config.yml:ro
    command: -config.file=/etc/promtail/config.yml

volumes:
  herrcht_logs:
```