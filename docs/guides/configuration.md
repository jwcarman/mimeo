# Configuration

The server is shared by the whole JVM, so its settings come from system properties, then
environment variables, then a `mimeo.properties` at the root of the test class path.

| Property | Environment variable | Default |
| --- | --- | --- |
| `mimeo.postgres.image` | `MIMEO_POSTGRES_IMAGE` | `postgres:17` |
| `mimeo.postgres.max-connections` | `MIMEO_POSTGRES_MAX_CONNECTIONS` | `200` |
| `mimeo.server.url` | `MIMEO_SERVER_URL` | none: mimeo starts a Testcontainers Postgres |
| `mimeo.server.username` | `MIMEO_SERVER_USERNAME` | required with the URL |
| `mimeo.server.password` | `MIMEO_SERVER_PASSWORD` | required with the URL |

## An external server

With `mimeo.server.url` set, mimeo uses that server instead of starting a container (for builds
with no Docker). The URL names a database the user can connect to and create databases from.
mimeo drops the databases it created there when the JVM exits.

```properties
# src/test/resources/mimeo.properties
mimeo.server.url=jdbc:postgresql://localhost:5432/postgres
mimeo.server.username=postgres
mimeo.server.password=postgres
```

## The connection pool

Each test context's pool defaults to `spring.datasource.hikari.maximum-pool-size=4` and
`minimum-idle=0`: Spring keeps every context open until the JVM exits, and Hikari's default of 10
connections each would exhaust the server. Your own test properties override both.
