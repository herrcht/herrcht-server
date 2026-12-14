# Escopo 0.4.0 — Persistência Zero-PII de E-mail (SHA-256), Gravatar Direto e Password Recovery

**Status:** Pendente (Prioridade #1 da versão `0.4.0`)  
**Módulos Impactados:** `iam` (Persistência, Serviços, DTOs, Shell CLI) e `herrcht_client` (Flutter)

---

## 1. Arquitetura e Motivação

O sistema não armazenará endereços de e-mail em texto puro no banco de dados (*Zero-PII Email Storage*):
1. **Persistência (`User.emailHash`):** A coluna `email` da entidade `User` será substituída por `email_hash` (`VARCHAR(64)`, única, indexada, `NOT NULL`), contendo o hash `SHA-256` em hexadecimal minúsculo do e-mail normalizado (`email.trim().toLowerCase(Locale.ROOT)`).
2. **Gravatar Nativo:** O padrão oficial do Gravatar (`https://0.gravatar.com/avatar/{sha256}`) utiliza exatamente o `SHA-256` hex minúsculo de 64 caracteres. O backend entregará `emailHash` diretamente nos DTOs de perfil, eliminando cálculo de hash no cliente e trafegando zero e-mails na API.
3. **Password Recovery In-Memory:** No fluxo de recuperação de senha, o usuário informa seu e-mail -> o backend calcula o `SHA-256` em memória -> localiza o `User` via `findByEmailHash(...)` -> dispara o `code_recovery` utilizando o e-mail presente apenas no escopo volátil da requisição (sem persistir em banco ou log) -> descarta após o envio.

---

## 2. Plano de Implementação

### 2.1. Backend (`io.github.herrcht.iam`)
* **Utilitário Centralizado (`EmailHashUtil`):**
  * `public static String sha256Hex(String rawEmail)`: normaliza (`trim().toLowerCase(Locale.ROOT)`) e retorna os 64 caracteres hexadecimais minúsculos do SHA-256.
* **Migração de Banco (Flyway/Liquibase ou DDL) & Entidade `User`:**
  * Substituir campo `email` por `emailHash` (`@Column(name = "email_hash", length = 64, nullable = false, unique = true)`).
  * Atualizar `UserRepository` (`findByEmailHash`, `existsByEmailHash`, `findByNicknameContainingIgnoreCaseOrEmailHash`).
* **Autenticação & Sessões (`CustomUserDetailsService`, `AuthenticatedUser`, `SessionService`):**
  * `CustomUserDetailsService.loadUserByUsername(String rawEmail)` calcula `EmailHashUtil.sha256Hex(rawEmail)` e busca por `findByEmailHash`.
  * `AuthenticatedUser.getUsername()` retorna `emailHash` (usado como `principalName` pelo Spring Session / Redis, removendo e-mails também das chaves de sessão!).
* **DTOs (`UserProfileResponse`, `AuthUserResponse`):**
  * Substituir `String email` por `String emailHash`.
* **Admin Shell CLI (`AdminCommandExecutor`):**
  * Permitir buscar/operar usuário por `<email|emailHash|userId>` convertendo automaticamente entradas que contenham `@` via `EmailHashUtil.sha256Hex(...)`.
* **Fluxo de Password Recovery (`POST /api/auth/password-recovery/request` e `/confirm`):**
  * Validar e-mail -> buscar `User` por `emailHash` -> gerar token/código temporário (TTL curto, ex.: 15 min) -> enviar e-mail em memória -> invalidar todas as sessões ao confirmar nova senha.

### 2.2. Cliente (`herrcht_client` — Flutter)
* Atualizar modelos `AuthUser` e `UserProfile` para mapear `emailHash` em vez de `email`.
* Atualizar widget de avatar para consumir `user.emailHash` diretamente na URL do Gravatar.
* Criar fluxo de recuperação de senha (tela de envio de e-mail + tela de código e nova senha).

---

## 3. Critérios de Aceite
- [ ] Nenhum e-mail em texto puro armazenado na tabela `users`, nas sessões do Redis ou nos arquivos de log.
- [ ] Login e registro funcionam transparentemente calculando `SHA-256` em memória.
- [ ] `GET /api/auth/me` retorna `emailHash` (64 chars hex) e o avatar Gravatar carrega no Flutter sem cálculo adicional.
- [ ] Fluxo de *password recovery* valida o `emailHash`, envia o código usando o e-mail apenas em memória e revoga sessões ativas após troca de senha.