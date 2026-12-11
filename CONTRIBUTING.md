### Integration Test Isolation & Mandatory Cleanup Policy

All integration tests (`*IntegrationTest`) share a cached Spring `ApplicationContext` and an in-memory H2 database across test runs in unpredictable execution order (both in Maven Surefire and IDE test runners).

**Mandatory Rule:** Every new or modified integration test class **must** implement an explicit cleanup lifecycle (`@AfterEach`, and `@BeforeEach` when mutating shared database tables or singleton beans) that restores the environment to its clean default state—even if an assertion fails mid-test:

1. **Database & Sessions:** Delete created entities in foreign-key dependency order and clear `SPRING_SESSION` (`DELETE FROM SPRING_SESSION`), or annotate the test class/method with `@Transactional` when HTTP session persistence is not required.
2. **In-Memory Singleton State:** Any test mutating mutable configuration beans (such as `ServerProperties` feature flags or `ServerReadinessService`) **must** reset every modified property back to its default value in `@AfterEach`.
3. **Filesystem Artifacts:** Any temporary files written to `@TempDir` shared across test methods in the same class must be deleted in `@AfterEach`.