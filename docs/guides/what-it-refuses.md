# What It Refuses

A context mimeo serves fails to start, with a message naming the setting, if:

- `spring.liquibase.url`, `user` or `password` is set: Liquibase would migrate another database;
- it defines a `JdbcConnectionDetails` bean (for example with `@ServiceConnection`): the
  application would connect somewhere else;
- it is being processed by Spring AOT: the database set at build time would be lost.

Each of these would leave the context running against a database other than its copy, so mimeo
stops rather than let a test pass against the wrong data.
