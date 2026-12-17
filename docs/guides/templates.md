# Templates

Each distinct migration setup gets its own template: the active profiles and every
`spring.liquibase.*` property. Most projects have one. Templates live for the test run.

A template is migrated by your application's own migration auto-configuration, so it holds
exactly what your application would build. Every test context with the same setup gets a copy
of it.

## Libraries that migrate their own tables

A library that migrates its own tables (such as
[migratory](https://github.com/jwcarman/migratory)) lists its auto-configuration in
`META-INF/spring/org.jwcarman.mimeo.MigrationAutoConfiguration.imports`, one class per line
(prefixed with `optional:` if it may be missing), so templates hold its tables too:

```text
optional:com.example.orders.OrdersMigrationAutoConfiguration
```

If its own properties change what it migrates, it lists their prefixes in
`META-INF/mimeo/template-key-prefixes`, one per line, and a change to any property under them
gets a template of its own:

```text
orders.migration.
```
