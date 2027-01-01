---
hide:
  - navigation
  - toc
---

<div class="jw-hero" markdown>

<p class="jw-hero__logo">
  <img src="assets/logo/stack.svg#only-light" alt="" width="112" height="112">
  <img src="assets/logo/stack-dark.svg#only-dark" alt="" width="112" height="112">
</p>

# mimeo

<p class="jw-hero__tagline">A migrated Postgres copy for every Spring test context, from one template migrated once.</p>

Java 25 · Spring Boot 4.1 · PostgreSQL · Liquibase

<p class="jw-hero__actions">
  <a class="md-button md-button--primary" href="guides/getting-started/">Get started</a>
  <a class="md-button" href="https://github.com/jwcarman/mimeo">View on GitHub</a>
</p>

</div>

Spring keeps a test context for every distinct test configuration. Give each one its own
Postgres container and its own run of every migration, and a suite spends most of its time
starting databases. Share one database between them, and their data collides.

mimeo starts one Postgres for the whole test run, migrates a template database in it once, and
gives each test context its own copy (`CREATE DATABASE … TEMPLATE …`), which takes milliseconds.

```java
import org.jwcarman.mimeo.MimeoDatabase;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
@MimeoDatabase
abstract class AbstractIT {}
```

## Why

**Your migrations, run once.** The template is migrated by your application's own migration
auto-configuration, so it holds exactly what your application would build. Each distinct
migration setup gets one template for the whole run.

**Your data source, left alone.** Your application keeps its own data source and connection pool:
mimeo only sets `spring.datasource.url`, `username` and `password`.

**No collisions.** Test classes that share a Spring context share its database; every other
context gets its own copy, and a context rebuilt after `@DirtiesContext` gets a new one.

**Docker optional.** With no Docker on the build machine, point mimeo at a Postgres server you
already have and it creates, and later drops, its databases there.

*mimeo?* Short for mimeograph: it ran copies off a stencil.

Start with [Getting Started](guides/getting-started.md).
