# Changelog

All notable changes to mimeo are documented here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and mimeo uses
[Semantic Versioning](https://semver.org/).

## [Unreleased]

## [0.2.0] - 2026-12-17

No API changes since 0.1.0.

### Changed

- The pom is built on `org.jwcarman:oss-parent` and declares the libraries mimeo uses directly
  (Spring Boot, Spring Framework, Testcontainers) rather than relying on transitive ones.

### Documentation

- A documentation site at https://jwcarman.org/mimeo/, with `llms.txt` for coding agents.
- The mimeo logo in the README and on the site.

## [0.1.0] - 2026-12-05

### Added

- `@MimeoDatabase` gives a Spring test context its own copy of a Postgres template database,
  migrated once per test run by the application's own migration auto-configurations, through
  `spring.datasource.*`; the application keeps its own data source and pool.
- `Mimeo.newDatabase()` for tests that start the application themselves.
- One Postgres per JVM: a Testcontainers container (`mimeo.postgres.image`,
  `mimeo.postgres.max-connections`) or an external server (`mimeo.server.*`), whose databases
  are dropped when the JVM exits.
- Migration libraries add their auto-configurations to
  `META-INF/spring/org.jwcarman.mimeo.MigrationAutoConfiguration.imports`.
- Test pools default to 4 connections and no idle connections.
- Contexts that set `spring.liquibase.url|user|password`, define a `JdbcConnectionDetails` bean
  or are processed by Spring AOT are refused with a message naming the setting.

### Requirements

- Java 25, Spring Boot 4.1 or later, Testcontainers 2, PostgreSQL 13 or later.

[Unreleased]: https://github.com/jwcarman/mimeo/compare/0.2.0...HEAD
[0.2.0]: https://github.com/jwcarman/mimeo/releases/tag/0.2.0
[0.1.0]: https://github.com/jwcarman/mimeo/releases/tag/0.1.0
