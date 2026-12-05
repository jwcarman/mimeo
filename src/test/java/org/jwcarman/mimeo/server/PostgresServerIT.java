/*
 * Copyright © 2026 James Carman
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.jwcarman.mimeo.server;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator.ReplaceUnderscores;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.testcontainers.postgresql.PostgreSQLContainer;

@DisplayNameGeneration(ReplaceUnderscores.class)
class PostgresServerIT {

  private static PostgreSQLContainer postgres;

  @BeforeAll
  static void start() {
    postgres = new PostgreSQLContainer("postgres:17");
    postgres.start();
  }

  @AfterAll
  static void stop() {
    postgres.stop();
  }

  private static PostgresServer external() {
    return PostgresServer.external(
        new ServerSettings.External(
            postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword()));
  }

  private static Connection connect(PostgresServer server, String database) throws SQLException {
    return DriverManager.getConnection(
        server.urlOf(database), server.username(), server.password());
  }

  private static List<String> databases() throws SQLException {
    try (var connection =
            DriverManager.getConnection(
                postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
        var rows = connection.createStatement().executeQuery("SELECT datname FROM pg_database")) {
      var names = new ArrayList<String>();
      while (rows.next()) {
        names.add(rows.getString(1));
      }
      return names;
    }
  }

  @Nested
  class When_the_server_is_external {

    @Test
    void creates_and_copies_databases_on_that_server() throws SQLException {
      var server = external();
      var template = DatabaseNames.template();
      var copy = DatabaseNames.copy();
      server.createDatabase(template);
      try (var connection = connect(server, template)) {
        connection.createStatement().execute("CREATE TABLE greeting (text varchar(20))");
      }

      server.copyDatabase(template, copy);

      try (var connection = connect(server, copy);
          var rows =
              connection
                  .createStatement()
                  .executeQuery(
                      "SELECT count(*) FROM information_schema.tables"
                          + " WHERE table_name = 'greeting'")) {
        rows.next();
        assertThat(rows.getInt(1)).isEqualTo(1);
      }
    }

    @Test
    void url_of_replaces_only_the_database() {
      var server =
          PostgresServer.external(
              new ServerSettings.External("jdbc:postgresql://h:1/test?ssl=false", "u", "p"));

      assertThat(server.urlOf("x")).isEqualTo("jdbc:postgresql://h:1/x?ssl=false");
    }

    @Test
    void drop_created_databases_drops_them_even_with_open_connections() throws SQLException {
      var server = external();
      var template = DatabaseNames.template();
      var copy = DatabaseNames.copy();
      server.createDatabase(template);
      server.copyDatabase(template, copy);

      try (var open = connect(server, copy)) {
        assertThat(open.isValid(1)).isTrue();
        server.dropCreatedDatabases();
      }

      assertThat(databases()).doesNotContain(template, copy);
    }

    @Test
    void drops_only_what_it_created() throws SQLException {
      var server = external();
      var other = DatabaseNames.copy();
      try (var connection =
          DriverManager.getConnection(
              postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())) {
        connection.createStatement().execute("CREATE DATABASE " + other);
      }
      server.createDatabase(DatabaseNames.template());

      server.dropCreatedDatabases();

      assertThat(databases()).contains(other);
    }
  }

  @Nested
  class When_the_server_is_a_container {

    @Test
    void starts_the_configured_image_with_the_configured_connection_limit() throws SQLException {
      var server =
          PostgresServer.container(new ServerSettings("postgres:17", 150, Optional.empty()));
      var name = DatabaseNames.copy();
      server.createDatabase(name);

      try (var connection = connect(server, name);
          var rows = connection.createStatement().executeQuery("SHOW max_connections")) {
        rows.next();
        assertThat(rows.getString(1)).isEqualTo("150");
      }
      assertThat(server.isExternal()).isFalse();
    }

    @Test
    void a_container_that_fails_to_start_rethrows_the_failure() {
      var settings = new ServerSettings("postgres:0-mimeo-no-such-tag", 10, Optional.empty());

      assertThatThrownBy(() -> PostgresServer.container(settings))
          .isInstanceOf(RuntimeException.class);
    }
  }
}
