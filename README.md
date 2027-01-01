<h1>
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/assets/logo/lockup-dark.svg">
    <img alt="mimeo" src="docs/assets/logo/lockup.svg" width="420">
  </picture>
</h1>

[![CI](https://github.com/jwcarman/mimeo/actions/workflows/maven.yml/badge.svg)](https://github.com/jwcarman/mimeo/actions/workflows/maven.yml)
[![Maven Central](https://img.shields.io/maven-central/v/org.jwcarman.mimeo/mimeo)](https://central.sonatype.com/namespace/org.jwcarman.mimeo)
[![Javadoc](https://img.shields.io/badge/javadoc-API-blue)](https://jwcarman.org/mimeo/api/latest/)
[![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg)](https://opensource.org/licenses/Apache-2.0)
[![Java](https://img.shields.io/badge/dynamic/xml?url=https://raw.githubusercontent.com/jwcarman/mimeo/main/pom.xml&query=//*[local-name()='java.release']/text()&label=Java&color=orange)](https://github.com/jwcarman/mimeo/blob/main/pom.xml)
[![CodeQL](https://github.com/jwcarman/mimeo/actions/workflows/codeql.yml/badge.svg)](https://github.com/jwcarman/mimeo/actions/workflows/codeql.yml)
[![OpenSSF Scorecard](https://api.scorecard.dev/projects/github.com/jwcarman/mimeo/badge)](https://scorecard.dev/viewer/?uri=github.com/jwcarman/mimeo)

[![Maintainability Rating](https://sonarcloud.io/api/project_badges/measure?project=jwcarman_mimeo&metric=sqale_rating)](https://sonarcloud.io/summary/new_code?id=jwcarman_mimeo)
[![Reliability Rating](https://sonarcloud.io/api/project_badges/measure?project=jwcarman_mimeo&metric=reliability_rating)](https://sonarcloud.io/summary/new_code?id=jwcarman_mimeo)
[![Security Rating](https://sonarcloud.io/api/project_badges/measure?project=jwcarman_mimeo&metric=security_rating)](https://sonarcloud.io/summary/new_code?id=jwcarman_mimeo)
[![Quality Gate Status](https://sonarcloud.io/api/project_badges/measure?project=jwcarman_mimeo&metric=alert_status)](https://sonarcloud.io/summary/new_code?id=jwcarman_mimeo)
[![Coverage](https://sonarcloud.io/api/project_badges/measure?project=jwcarman_mimeo&metric=coverage)](https://sonarcloud.io/summary/new_code?id=jwcarman_mimeo)

A migrated Postgres copy for every Spring test context, from one template migrated once.

Spring keeps a test context for every distinct test configuration. Give each one its own
Postgres container and its own run of every migration, and a suite spends most of its time
starting databases. Share one database between them, and their data collides.

Mimeo starts one Postgres for the whole test run, migrates a template database in it once, and
gives each test context its own copy (`CREATE DATABASE … TEMPLATE …`), which takes milliseconds.
The template is migrated by your application's own migration auto-configuration, so it holds
exactly what your application would build. Your application keeps its own data source and
connection pool: Mimeo only sets `spring.datasource.url`, `username` and `password`.

*Mimeo?* Short for mimeograph: it ran copies off a stencil.

## Using it

```xml
<dependency>
  <groupId>org.jwcarman.mimeo</groupId>
  <artifactId>mimeo</artifactId>
  <version>0.2.0</version>
  <scope>test</scope>
</dependency>
```

Annotate the test class, a base class, the class enclosing your `@Nested` tests, or an annotation
of your own:

```java
import org.jwcarman.mimeo.MimeoDatabase;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
@MimeoDatabase
abstract class AbstractIT {}
```

Test classes that share a Spring context share its database. A context rebuilt after
`@DirtiesContext` gets a new copy.

A test that starts the application itself asks for a database directly:

```java
import org.jwcarman.mimeo.Mimeo;
import org.springframework.boot.builder.SpringApplicationBuilder;

var db = Mimeo.newDatabase();
new SpringApplicationBuilder(MyApplication.class)
    .run("--spring.datasource.url=" + db.url(),
         "--spring.datasource.username=" + db.username(),
         "--spring.datasource.password=" + db.password());
```

`newDatabase()` uses the template of the default environment: the class path's `application.*`
files, system properties and environment variables, with no profiles.

## Templates

Each distinct migration setup gets its own template: the active profiles and every
`spring.liquibase.*` property. Most projects have one. Templates live for the test run.

A library that migrates its own tables (such as
[migratory](https://github.com/jwcarman/migratory)) lists its auto-configuration in
`META-INF/spring/org.jwcarman.mimeo.MigrationAutoConfiguration.imports`, one class per line
(prefixed with `optional:` if it may be missing), so templates hold its tables too. If its own
properties change what it migrates, it lists their prefixes in
`META-INF/mimeo/template-key-prefixes`, one per line.

## Configuration

The server is shared by the whole JVM, so its settings come from system properties, then
environment variables, then a `mimeo.properties` at the root of the test class path.

| Property | Environment variable | Default |
| --- | --- | --- |
| `mimeo.postgres.image` | `MIMEO_POSTGRES_IMAGE` | `postgres:17` |
| `mimeo.postgres.max-connections` | `MIMEO_POSTGRES_MAX_CONNECTIONS` | `200` |
| `mimeo.server.url` | `MIMEO_SERVER_URL` | none: Mimeo starts a Testcontainers Postgres |
| `mimeo.server.username` | `MIMEO_SERVER_USERNAME` | required with the URL |
| `mimeo.server.password` | `MIMEO_SERVER_PASSWORD` | required with the URL |

With `mimeo.server.url` set, Mimeo uses that server instead of starting a container (for builds
with no Docker). The URL names a database the user can connect to and create databases from.
Mimeo drops the databases it created there when the JVM exits.

Each test context's pool defaults to `spring.datasource.hikari.maximum-pool-size=4` and
`minimum-idle=0`: Spring keeps every context open until the JVM exits, and Hikari's default of 10
connections each would exhaust the server. Your own test properties override both.

## What it refuses

A context Mimeo serves fails to start, with a message naming the setting, if:

- `spring.liquibase.url`, `user` or `password` is set: Liquibase would migrate another database;
- it defines a `JdbcConnectionDetails` bean (for example with `@ServiceConnection`): the
  application would connect somewhere else;
- it is being processed by Spring AOT: the database set at build time would be lost.

## Requirements

- Java 25, Spring Boot 4.1 or later, Testcontainers 2
- PostgreSQL 13 or later, and only PostgreSQL: not MySQL, MariaDB, H2 or any other database
- Liquibase (Flyway is not supported yet), or no migrations at all: the template is then empty,
  and Hibernate's `spring.jpa.hibernate.ddl-auto` builds the schema in each copy as its context
  starts

## Compared with Zonky

[embedded-database-spring-test](https://github.com/zonkyio/embedded-database-spring-test) also
copies template databases, for more databases and with Flyway. It replaces the application's
`DataSource` with an unpooled one, so tests no longer run on the application's pool; Mimeo
leaves the data source alone and only sets its properties.
