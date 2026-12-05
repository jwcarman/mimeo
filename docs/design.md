# Mimeo: a migrated Postgres copy for every Spring test context

Status: design, not built. Coordinates `org.jwcarman.mimeo:mimeo` (free on Maven Central and
GitHub as of 2026-12-05). This doc lives in Fabio until the `jwcarman/mimeo` repository exists.

## Why

Fabio's test suite used to start a Postgres container and run every Liquibase migration for each
distinct Spring test context: 19 containers a run. `TestPostgres` (commit ac93f67) replaced that with
one container per JVM, a template database migrated once, and `CREATE DATABASE … TEMPLATE …` per
context. That halved the database-backed tests (14.1 s to 6.4 s). `noir-app-template` has its own
`TestDatabase` doing half of the job (shared server, a database per context, external server when
there is no Docker) but migrates every database from scratch. Mimeo is one library both use, and any
Spring Boot project on Postgres can.

## Goals

- One Postgres per test JVM: a Testcontainer, or an external server when one is configured.
- Each distinct migration setup is migrated once, into a template database, by the project's own
  migration auto-configuration, so the template is exactly what the application would build
  (changelog paths in `DATABASECHANGELOG` match, migratory's library changelogs run, Liquibase
  contexts, labels and parameters apply).
- Each Spring test context that asks gets its own copy of the template, through
  `spring.datasource.*` properties. The application keeps its own `DataSource` and Hikari pool.
- A static call hands a test its own migrated database directly, for tests that start the
  application themselves (Fabio's `CardRestartIT`, `NoKeyNoStartIT`).
- Defaults that survive many cached contexts on one server: small pools, a server that allows
  more connections than Postgres's default.

## Non-goals

- Databases other than Postgres (template databases are a Postgres feature).
- Flyway in v1. The design leaves room for it (see "Migration auto-configurations"); it is not
  built or tested in v1.
- A fresh database per test method or per class without a new context. A test that needs a clean
  database uses `@DirtiesContext` and gets a new context, and so a new copy.
- Spring Boot 3 support. Boot 4 and Testcontainers 2 only.
- Spring AOT / native test runs. When AOT test processing or generated artifacts are detected
  (`AotDetector`, `TestAotDetector`), the customizer fails with a clear message rather than baking a
  database URL into generated code. noir's native profile only builds the application; its tests
  run on the JVM.

## Anti-goals (would make it a failure even if it works)

- Replacing or wrapping the application's `DataSource` bean. The Zonky spike (below) did that: the
  tests ran on an unpooled `PGSimpleDataSource` instead of Hikari and were 25–35 % slower.
- Migrating the template any way other than the application does: a template that differs from
  what the application builds hides migration bugs.
- Logging warnings in a clean run, or needing any warning suppression in user code.
- Costing a context that does not ask for a database anything.

## Prior art (2026-12-05)

- **Zonky embedded-database-spring-test 2.8.0** does template databases with Testcontainers,
  Liquibase and Flyway. Spiked in Fabio (branch `spike/zonky`): every test passed, but warm runs were
  87–98 s against 76–78 s for `TestPostgres` (IT classes 48–52 s against 37–38 s). It swaps the
  `DataSource` for an unpooled one, has no public "new database" call, needs its Testcontainers 1.x
  dependencies excluded for Testcontainers 2 (its issue #316), lists Boot only to 4.0.x, and logs a
  `BeanPostProcessorChecker` warning (fix merged, unreleased).
- **java-postgresql-test-pool** (JitPack only), **rieske/dbtest** (no Spring), **IntegreSQL** (Go
  server, no Java client): not usable as dependencies.

Full notes: the side-session notes folder, `test-db-library-prior-art.md`.

## Approaches considered

**Adopting Zonky** — rejected after the spike, for the reasons above.

**Migrating the template** (James picked the mini Spring app):

1. *A mini Spring application* (picked): start a small Spring context against the template
   database with the test's own environment and only the migration auto-configurations, then close
   it. Migrations run exactly as in the application; costs about a second once per template.
2. *Read `spring.liquibase.*` and run `SpringLiquibase` directly* (what `TestPostgres` does,
   generalised): simpler, but misses migratory and any customised Liquibase setup.

**Opting in** (James picked the annotation):

1. *An annotation read by a `ContextCustomizerFactory`* (picked): explicit, works with test slices,
   sets properties before the context starts.
2. *Automatic for every context when the jar is on the classpath*: no code, but no clean way out,
   and contexts that never touch the database pay for a copy.
3. *`@Import` of a configuration class* (Fabio today): slices don't always honour it in time.

**Granularity**: a database per context (as Fabio and noir do today) plus the static call. A
per-test refresh would mean swapping the datasource inside a live context, which is the anti-goal.

## The design

### Public surface

- `@MimeoDatabase` (name is the builder's call; must not clash with Spring's own annotations): put
  on a test class, a superclass, an enclosing class of a `@Nested` class, or a meta-annotation.
  Found with `TestContextAnnotationUtils` so all of those work.
- `Mimeo.newDatabase()` returns `Mimeo.Database(String url, String username, String password)`: a
  migrated copy of the template built from the default environment (see "Static calls").
- Nothing else public in v1 except the configuration keys below.

### How a context gets its database

1. A `ContextCustomizerFactory`, registered in `META-INF/spring.factories`, returns a customizer
   only when the test class carries the annotation. The customizer's `equals`/`hashCode` are
   constant (all instances equal) so it never splits Spring's context cache: two classes that
   would share a context still share it, and so share a database.
2. When Spring builds the context, the customizer:
   - works out the template key from the context's environment (see "Templates");
   - asks the shared server for that template, building it the first time;
   - creates a copy (`CREATE DATABASE <copy> TEMPLATE <template>`);
   - adds a property source **first** with `spring.datasource.url`, `username` and `password`
     pointing at the copy, and one **last** with the pool defaults (so the project's own test
     properties override them).
3. The application then starts normally. Its own Liquibase runs against the copy and finds
   nothing to do.

### Templates

- A template is identified by the settings that change what migrations do: the active profiles
  and every property under `spring.liquibase.*`, plus prefixes contributed by migration
  libraries (see below). Two contexts with the same values share a template; most projects have
  one. Exactly which values go into the key is the builder's call; it must err towards building
  an extra template rather than sharing a wrong one.
- To build one: `CREATE DATABASE <template>`, then refresh a plain
  `AnnotationConfigApplicationContext` (not a `SpringApplication`) whose environment holds a copy of
  the test context's property sources, with the datasource properties pointing at the template,
  and which imports only the migration auto-configurations. Close it, and the pool closes with it.
  *(Changed after review.)* A `SpringApplication` would run every `ApplicationListener` and
  `EnvironmentPostProcessor` in `spring.factories`: `LoggingApplicationListener` would re-initialise
  and then clean up logging while the test context is starting, and config data would load a
  second time. A plain context avoids both. It still migrates as the application does, because by
  the time a context customizer runs, the test context's environment already holds the loaded
  config data (profiles, `application.yml`, test properties), and the auto-configurations are
  the application's own. `@ImportAutoConfiguration` honours `@AutoConfiguration(before/after)`, so
  migratory's ordering ahead of Boot's Liquibase holds.
- Postgres refuses to copy a database with open connections. Template building and copying are
  serialised per JVM; the mini application must close every connection before the first copy.
- Mimeo fails fast, with a message naming the setting, when a context it serves sets
  `spring.liquibase.url`, `spring.liquibase.user` or `spring.liquibase.password`, or defines a
  `JdbcConnectionDetails` bean (for example through `@ServiceConnection`): either would send the
  application, or its Liquibase, somewhere other than the copy. The check for the bean runs as a
  `BeanFactoryPostProcessor` the customizer registers. Neither Fabio nor noir does either.
- If building a template fails, the exception carries the migration's own failure as its cause and
  every context that needs that template fails the same way (no retry storm).

### Migration auto-configurations

The mini application imports Boot's `DataSourceAutoConfiguration`
(`org.springframework.boot.jdbc.autoconfigure`) and `LiquibaseAutoConfiguration`
(`org.springframework.boot.liquibase.autoconfigure`), plus every class listed in
`META-INF/spring/org.jwcarman.mimeo.MigrationAutoConfiguration.imports` on the classpath (the
same file format as Boot's `AutoConfiguration.imports`). A migration library such as migratory
lists its auto-configuration there, so Mimeo never depends on it. In v1 this extension point is
proven by a test-only fake migration library inside Mimeo's own tests; migratory shipping its
imports file is a separate migratory release afterwards (neither Fabio nor noir uses migratory). The same file can name extra
property prefixes for the template key (format is the builder's call). Flyway support later is
one more entry, not a new module. Auto-configurations missing from the classpath are skipped.

### The server

- One per JVM, started on first use, held in a lazily initialised holder.
- **Container** (default): Testcontainers 2 `PostgreSQLContainer`, image default `postgres:17`,
  started with `max_connections=200`. Ryuk removes it.
- **External server**: when `MIMEO_SERVER_URL` (with `MIMEO_SERVER_USERNAME`,
  `MIMEO_SERVER_PASSWORD`) or the system properties `mimeo.server.url`, `.username`, `.password`
  are set, no container starts. The URL names a database the user can connect to and create
  databases from. Username and password are required with the URL.
- Server settings are JVM-wide, so they are read from environment variables, system properties
  and an optional `mimeo.properties` at the test classpath root (like `testcontainers.properties`),
  never from one test context's environment: `mimeo.postgres.image`,
  `mimeo.postgres.max-connections`, and the server keys above.
- Database names are generated, never taken from input: `mimeo_t_<12 hex>` for templates and
  `mimeo_<12 hex>` for copies, random so that several JVMs can share an external server.
- On an external server, Mimeo drops the databases it created when the JVM exits, best effort,
  with `DROP DATABASE … WITH (FORCE)`, because shutdown hooks run in no fixed order and Spring's
  contexts may still hold connections. A failure is logged at debug, not warned.
- Mimeo needs Postgres 13 or later (for `WITH (FORCE)`). Fabio runs 17, noir 16.

### Pool defaults (lowest priority, overridable)

- `spring.datasource.hikari.maximum-pool-size=4`
- `spring.datasource.hikari.minimum-idle=0`

Spring keeps every context open until the JVM exits; with Hikari's default of 10 idle connections
each, a run with many contexts runs the server out of connections.

### Static calls

`Mimeo.newDatabase()` builds (or reuses) the template for the default environment: the classpath
`application.properties`/`application.yml` and system properties, with no profiles, the same as a
plain `SpringApplication` would see. It returns the coordinates; the caller passes them as
arguments when it starts its own application. With no test context to copy, the environment is
prepared the way Boot loads config data, without `LoggingApplicationListener` or any other
listener (how is the builder's call). No profile variant in v1: Fabio's `CardRestartIT` starts with
a `test` profile that has no profile file, and noir's `dev`/`prod` profiles change nothing about
Liquibase.

## Adopting it

- **Fabio**: delete `TestPostgres`, put `@MimeoDatabase` on `AbstractIT` and the 16 other classes
  that import `TestPostgres` (or a Fabio meta-annotation), `CardRestartIT` uses
  `Mimeo.newDatabase()`, `NoKeyNoStartIT` too, and drop `maximum-pool-size` from the test
  properties. Expect the timings of ac93f67 or better.
- **noir-app-template**: replace `TestDatabase` and its `Initializer` with the annotation on
  `AppTest`, `E2eIT` uses `Mimeo.newDatabase()`, and noir's runtime sets `MIMEO_SERVER_*` instead
  of `NOIR_TEST_DATABASE_*`. Its databases now arrive migrated.

## Constraints

- Java and Spring Boot versions follow James's other libraries (Boot 4.x, Testcontainers 2.x).
- James's rules: no warning suppression, no star imports, no fully qualified type names in code,
  JUnit tests in snake_case with `@DisplayNameGeneration(ReplaceUnderscores.class)` and `@Nested`.
- Apache 2.0, published to Maven Central through the usual GitHub-release workflow
  (`cutting-oss-release`), SonarCloud like migratory.

## Left to the builder

- The annotation's final name, and whether `Mimeo.Database` is a nested record.
- Exactly which properties make up the template key, and the imports-file format for extra
  prefixes.
- Internal package layout and class names.
- The library's own tests: they need Docker; an external-server test can run against the same
  container by setting the system properties.
