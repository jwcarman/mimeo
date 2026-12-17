---
name: mimeo
description: Use when writing or fixing Spring Boot integration tests that need a PostgreSQL database with the Mimeo library (org.jwcarman.mimeo:mimeo) - annotating tests with @MimeoDatabase, starting an application in a test with Mimeo.newDatabase(), configuring the shared Postgres (mimeo.properties, an external server for builds without Docker), sizing the connection pool, or making a library's own Liquibase migrations part of Mimeo's template.
---

# Mimeo

Mimeo gives every Spring test context its own copy of a PostgreSQL template database. It starts
one Postgres per test JVM, migrates the template once with the application's own Liquibase
auto-configuration, and copies it (`CREATE DATABASE … TEMPLATE …`) for each context in
milliseconds. It sets only `spring.datasource.url`, `username` and `password`.

This skill covers Mimeo 0.1.x. The project's version is the `org.jwcarman.mimeo:mimeo` dependency
in its `pom.xml` or `build.gradle`. Full docs: https://jwcarman.org/mimeo/ (index for agents:
https://jwcarman.org/mimeo/llms.txt).

## Rules

- **Add Mimeo at `test` scope only.** It is test support: it brings Testcontainers, the
  PostgreSQL driver and HikariCP to the tests, and has no place in the application.
- **Put `@MimeoDatabase` on one abstract base class** that every database test extends. The
  annotation is `@Inherited`, and one base class keeps one Spring context, so the tests share one
  database copy instead of building a context each.
- **Keep the application's own `DataSource` and pool.** Mimeo only sets the three
  `spring.datasource.*` properties; replacing the data source, or starting your own
  `PostgreSQLContainer`, bypasses the copy.
- **Never use `@ServiceConnection`, a `JdbcConnectionDetails` bean, or `spring.liquibase.url`,
  `user` or `password` in a context Mimeo serves.** Each points the application or Liquibase at
  another database, so the context fails to start with a message naming the setting.
- **Liquibase only.** Mimeo migrates with Spring Boot's Liquibase auto-configuration; Flyway is not
  supported yet. The changelog is the application's own (`spring.liquibase.change-log`, default
  `classpath:/db/changelog/db.changelog-master.yaml`).
- **Server settings never go in `application.*`.** The Postgres is shared by the whole JVM, so
  its settings are system properties, environment variables, or `src/test/resources/mimeo.properties`.
- **Don't run these tests under Spring AOT** (`spring.aot.processing`): Mimeo refuses it, since
  the database chosen at build time would be lost.

## Recipe: integration tests for a Spring Boot application

The application already has Spring Boot 4.1 or later, `spring-boot-starter-jdbc` (or JPA), the
PostgreSQL driver, and a Liquibase changelog that creates an `orders` table.

**1. The dependency** (Maven; for Gradle, `testImplementation("org.jwcarman.mimeo:mimeo:0.1.0")`):

```xml
<dependency>
  <groupId>org.jwcarman.mimeo</groupId>
  <artifactId>mimeo</artifactId>
  <version>0.1.0</version>
  <scope>test</scope>
</dependency>
```

**2. The base class**, `src/test/java/com/example/orders/AbstractIT.java`:

```java
package com.example.orders;

import org.jwcarman.mimeo.MimeoDatabase;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
@MimeoDatabase
public abstract class AbstractIT {}
```

**3. A test**, `src/test/java/com/example/orders/OrdersIT.java`:

```java
package com.example.orders;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

class OrdersIT extends AbstractIT {

  @Autowired private JdbcClient jdbc;

  @Test
  void migrations_have_run() {
    var count = jdbc.sql("select count(*) from orders").query(Integer.class).single();
    assertThat(count).isZero();
  }
}
```

Classes named `*IT` run under the Maven Failsafe plugin (`mvn verify`), which the project must
bind (`integration-test` and `verify` goals); without it they never run. If the project runs
everything under Surefire, name the class `*Test` instead.

**4. Without Docker**, point Mimeo at an existing server in
`src/test/resources/mimeo.properties`. The user must be able to create databases; Mimeo drops the
ones it created when the JVM exits:

```properties
mimeo.server.url=jdbc:postgresql://localhost:5432/postgres
mimeo.server.username=postgres
mimeo.server.password=postgres
```

## A test that starts the application itself

`Mimeo.newDatabase()` returns a `Mimeo.Database` record with a fresh copy of the template built
from the default environment (the class path's `application.*` files, system properties and
environment variables, with no profiles):

```java
var db = Mimeo.newDatabase();
var context =
    new SpringApplicationBuilder(OrdersApplication.class)
        .run(
            "--spring.datasource.url=" + db.url(),
            "--spring.datasource.username=" + db.username(),
            "--spring.datasource.password=" + db.password());
```

Close the returned `ConfigurableApplicationContext` when the test ends.

## Templates

Each distinct migration setup gets its own template, built once per test run: the active
profiles plus every `spring.liquibase.*` property. Most projects have one. A test with
`@ActiveProfiles` or its own `spring.liquibase.*` values gets another template, migrated once.

A library that migrates its own tables makes them part of every template by listing its
auto-configuration in `src/main/resources/META-INF/spring/org.jwcarman.mimeo.MigrationAutoConfiguration.imports`
(one class per line, prefixed `optional:` if it may be missing), and the prefixes of properties
that change what it migrates in `src/main/resources/META-INF/mimeo/template-key-prefixes`:

```text
optional:com.example.audit.AuditMigrationAutoConfiguration
```

```text
audit.migration.
```

## Settings

| Property | Environment variable | Default |
| --- | --- | --- |
| `mimeo.postgres.image` | `MIMEO_POSTGRES_IMAGE` | `postgres:17` |
| `mimeo.postgres.max-connections` | `MIMEO_POSTGRES_MAX_CONNECTIONS` | `200` |
| `mimeo.server.url` | `MIMEO_SERVER_URL` | none: a Testcontainers Postgres |
| `mimeo.server.username` | `MIMEO_SERVER_USERNAME` | required with the URL |
| `mimeo.server.password` | `MIMEO_SERVER_PASSWORD` | required with the URL |

Each context's pool defaults to `spring.datasource.hikari.maximum-pool-size=4` and `minimum-idle=0`,
because Spring keeps every cached context open until the JVM exits. Set your own values in the
test's properties to override them; keep contexts × pool size under `mimeo.postgres.max-connections`.

## Where things live

`org.jwcarman.mimeo` is the whole API: `MimeoDatabase`, `Mimeo`, `Mimeo.Database`,
`MigrationAutoConfiguration`. The `org.jwcarman.mimeo.context`, `.server` and `.template` packages
are internal: don't import them.

## Pitfalls

- "too many clients already": too many cached contexts, each with a pool. Share one base class,
  avoid needless `@MockitoBean` or property differences between test classes, or raise
  `mimeo.postgres.max-connections`.
- A `@DirtiesContext` test gets a new copy, not a cleaned one: data written before it stays in
  the old copy.
- Tests in one context share a database: a test that commits rows sees rows other tests in that
  context committed. Use `@Transactional` tests or delete what the test wrote.
- Testcontainers needs Docker; on a machine without it, use `mimeo.server.url` rather than
  disabling the tests.
- Requirements: Java 25, Spring Boot 4.1 or later, Testcontainers 2, PostgreSQL 13 or later.
