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
import static org.assertj.core.api.Assertions.assertThatCode;

import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator.ReplaceUnderscores;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.testcontainers.postgresql.PostgreSQLContainer;

@DisplayNameGeneration(ReplaceUnderscores.class)
class ServersIT {

  private static ServerSettings externalSettings(PostgreSQLContainer postgres) {
    return new ServerSettings(
        "postgres:17",
        200,
        Optional.of(
            new ServerSettings.External(
                postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())));
  }

  private static List<String> databases(PostgreSQLContainer postgres) throws SQLException {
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
    void a_shutdown_hook_drops_the_databases_mimeo_created() throws SQLException {
      try (var postgres = new PostgreSQLContainer("postgres:17")) {
        postgres.start();
        var hooks = new ArrayList<Thread>();

        var server = Servers.start(externalSettings(postgres), hooks::add);
        var name = DatabaseNames.copy();
        server.createDatabase(name);
        assertThat(databases(postgres)).contains(name);

        assertThat(server.isExternal()).isTrue();
        assertThat(hooks).hasSize(1);
        hooks.getFirst().run();
        assertThat(databases(postgres)).doesNotContain(name);
      }
    }

    @Test
    void the_shutdown_hook_ignores_a_server_that_is_already_gone() {
      try (var postgres = new PostgreSQLContainer("postgres:17")) {
        postgres.start();
        var hooks = new ArrayList<Thread>();
        var server = Servers.start(externalSettings(postgres), hooks::add);
        server.createDatabase(DatabaseNames.copy());
        postgres.stop();

        assertThatCode(() -> hooks.getFirst().run()).doesNotThrowAnyException();
      }
    }
  }
}
