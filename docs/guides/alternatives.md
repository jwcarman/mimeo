# Compared with Zonky

[embedded-database-spring-test](https://github.com/zonkyio/embedded-database-spring-test) also
copies template databases, for more databases and with Flyway. It replaces the application's
`DataSource` with an unpooled one, so tests no longer run on the application's pool; mimeo
leaves the data source alone and only sets its properties.
