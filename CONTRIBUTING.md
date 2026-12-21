# Contributing to Herrcht Server

Thank you for your interest in contributing to **Herrcht Server** (`herrcht-server`).

We currently follow a **Just-In-Time (JIT)** governance model while the project is under active early development. Before opening an issue or pull request, please read our [Code of Conduct](CODE_OF_CONDUCT.md).

## Prerequisites

- **Java 25** (Temurin / OpenJDK 25)
- **Maven** (use the included `./mvnw` wrapper)
- **PostgreSQL** (for local runtime validation; automated tests run on in-memory H2)
- **Docker** *(optional, for building/testing container images and Redis-backed sessions)*

## Getting Started

```bash
# Run compilation and automated tests
./mvnw test -B

# Package the executable JAR (skipping tests)
./mvnw package -DskipTests -B

```

## Development Workflow

1. **Branch from `main`** using a descriptive branch name (e.g., `feat/...`, `fix/...`, `docs/...`, `refactor/...`).
2. **Keep changes focused** and aligned with existing **Spring Modulith** module boundaries (`shared`, `iam`, `game`, `messaging`, `moderation`, etc.).
3. **Commit messages:** Prefer clear [Conventional Commits](https://www.conventionalcommits.org/) in English (e.g., `feat:`, `fix:`, `docs:`, `test:`, `refactor:`, `chore:`).
4. **Documentation & code comments:** Write all code comments, repository documentation, commit messages, and pull request descriptions in **English**.
5. **Run `./mvnw test -B`** before submitting your pull request.

---

## Testing Standards

### Integration Test Isolation & Mandatory Cleanup Policy

All integration tests (`*IntegrationTest`) share a cached Spring `ApplicationContext` and an in-memory H2 database across test runs in unpredictable execution order (both in Maven Surefire and IDE test runners).

**Mandatory Rule:** Every new or modified integration test class **must** implement an explicit cleanup lifecycle (`@AfterEach`, and `@BeforeEach` when mutating shared database tables or singleton beans) that restores the environment to its clean default state—even if an assertion fails mid-test:

1. **Database & Sessions:** Delete created entities in foreign-key dependency order and clear `SPRING_SESSION` (`DELETE FROM SPRING_SESSION`), or annotate the test class/method with `@Transactional` when HTTP session persistence is not required.
2. **In-Memory Singleton State:** Any test mutating mutable configuration beans (such as `ServerProperties` feature flags or `ServerReadinessService`) **must** reset every modified property back to its default value in `@AfterEach`.
3. **Filesystem Artifacts:** Any temporary files written to `@TempDir` shared across test methods in the same class must be deleted in `@AfterEach`.

### General Test Guidelines

* Avoid relying on execution order between test methods or test classes.
* Keep Mockito stubbings strict and minimal (do not leave unused stubs in `@BeforeEach`).
* When modifying authentication, WebSocket handshakes, or exception logging, add tests confirming that sensitive values (such as raw tokens, session IDs, or passwords) never appear in log output.

---

## Security & Privacy Guidelines

When contributing code or opening issues/PRs:

* **Never log raw secrets or PII:** Do not log `X-Auth-Token`, query-string tokens, passwords, or raw email addresses. Use `LogContextHelper` for sanitization and tokenized references (`session_ref`).
* **CORS:** Never configure or default `HERRCHT_CORS_ALLOWED_ORIGINS` to `*`.
* **Database changes:** All schema changes must be delivered via versioned **Liquibase** migrations.
* **Disclosing vulnerabilities:** Do not post exploitable security details publicly in issues; contact the maintainer (`@cosmosurtada`) privately when reporting sensitive vulnerabilities.

## Pull Request Checklist

Before requesting a review, verify that:

* [ ] Your branch is up to date with `main`.
* [ ] All unit and integration tests pass (`./mvnw test -B`).
* [ ] New or modified `*IntegrationTest` classes follow the **Mandatory Cleanup Policy** above.
* [ ] No raw tokens, secrets, or unnecessary environment-specific files are committed.
* [ ] Documentation and comments are written in English.
* [ ] You have followed the [Code of Conduct](CODE_OF_CONDUCT.md).

## License

By contributing to `herrcht-server`, you agree that your contributions will be licensed under the **GNU Affero General Public License v3.0 (AGPL-3.0)**, the same license that covers this project. See [LICENSE](LICENSE) for details.