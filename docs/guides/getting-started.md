# Getting Started

## Add the dependency

mimeo is a test dependency:

```xml
<dependency>
  <groupId>org.jwcarman.mimeo</groupId>
  <artifactId>mimeo</artifactId>
  <version>0.1.0</version>
  <scope>test</scope>
</dependency>
```

## Annotate your tests

Put `@MimeoDatabase` on the test class, a base class, the class enclosing your `@Nested` tests,
or an annotation of your own:

```java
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
var db = Mimeo.newDatabase();
new SpringApplicationBuilder(MyApplication.class)
    .run("--spring.datasource.url=" + db.url(),
         "--spring.datasource.username=" + db.username(),
         "--spring.datasource.password=" + db.password());
```

`newDatabase()` uses the template of the default environment: the class path's `application.*`
files, system properties and environment variables, with no profiles.

## Requirements

- Java 25, Spring Boot 4.1 or later, Testcontainers 2
- PostgreSQL 13 or later
- Liquibase (Flyway is not supported yet)

Next: [Templates](templates.md), and when each is built.
