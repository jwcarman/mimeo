# Getting Started

## Add the dependency

mimeo is a test dependency:

```xml
<dependency>
  <groupId>org.jwcarman.mimeo</groupId>
  <artifactId>mimeo</artifactId>
  <version>0.2.0</version>
  <scope>test</scope>
</dependency>
```

## Annotate your tests

Put `@MimeoDatabase` on the test class, a base class, the class enclosing your `@Nested` tests,
or an annotation of your own:

```java
import org.jwcarman.mimeo.MimeoDatabase;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
@MimeoDatabase
abstract class AbstractIT {}
```

Test classes that share a Spring context share its database. A context rebuilt after
`@DirtiesContext` gets a new copy.

mimeo sets only `spring.datasource.url`, `username` and `password`; your application's data
source and connection pool are the ones it runs with. See
[Configuration](configuration.md#the-connection-pool) for the pool sizes mimeo defaults to.

## Ask for a database directly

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

## Test slices

`@MimeoDatabase` works on test slices such as `@JdbcTest` and `@DataJpaTest`. mimeo sets
`spring.test.database.replace=none` as a default, so the slice keeps the copy instead of swapping
in an embedded database; you don't need `@AutoConfigureTestDatabase`. An explicit
`@AutoConfigureTestDatabase(replace = ...)` on the test still wins over that default.

```java
import org.jwcarman.mimeo.MimeoDatabase;
import org.springframework.boot.jdbc.test.autoconfigure.JdbcTest;

@JdbcTest
@MimeoDatabase
class OrderQueriesIT {}
```

## Between test methods

mimeo gives each test context a copy; it does not reset the copy between test methods or test
classes that share the context. For a clean database per method, use either:

- a test-managed transaction, rolled back after each method: `@Transactional` on the test class
  (slices such as `@JdbcTest` and `@DataJpaTest` already are). It covers work done on the test's
  own thread, not requests served on a real port;
- `@DirtiesContext(classMode = ClassMode.AFTER_EACH_TEST_METHOD)`: Spring rebuilds the context,
  and the new context gets a new copy. The copy takes milliseconds; the context restart is the
  cost.

## Tests in parallel

Tests that run in parallel in one JVM share its Postgres; mimeo makes copies one at a time and
names each one at random, so contexts never share a copy by accident. Each forked test JVM
(Surefire or Failsafe `forkCount`) starts its own container. With `mimeo.server.url` set, the
forks share that server, and each JVM drops only the databases it created.

## Requirements

- Java 25, Spring Boot 4.1 or later, Testcontainers 2
- PostgreSQL 13 or later, and only PostgreSQL: not MySQL, MariaDB, H2 or any other database
- Liquibase (Flyway is not supported yet), or no migrations at all: the template is then empty,
  and Hibernate's `spring.jpa.hibernate.ddl-auto` builds the schema in each copy as its context
  starts

Next: [Templates](templates.md), and when each is built.
