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
package org.jwcarman.mimeo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import java.sql.DriverManager;
import java.sql.SQLException;

import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator.ReplaceUnderscores;
import org.junit.jupiter.api.Test;
import org.jwcarman.mimeo.fixture.FixtureApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;

@DisplayNameGeneration(ReplaceUnderscores.class)
class MimeoNewDatabaseIT {

  private static long count(Mimeo.Database database, String sql) throws SQLException {
    try (var connection =
            DriverManager.getConnection(database.url(), database.username(), database.password());
        var rows = connection.createStatement().executeQuery(sql)) {
      rows.next();
      return rows.getLong(1);
    }
  }

  @Test
  void the_database_is_migrated() throws SQLException {
    var database = Mimeo.newDatabase();

    assertThat(
            count(
                database,
                "SELECT count(*) FROM information_schema.tables WHERE table_name = 'greeting'"))
        .isEqualTo(1);
  }

  @Test
  void each_call_gives_a_new_database() {
    assertThat(Mimeo.newDatabase().url()).isNotEqualTo(Mimeo.newDatabase().url());
  }

  @Test
  void the_application_starts_on_it() throws SQLException {
    var database = Mimeo.newDatabase();
    var changes = count(database, "SELECT count(*) FROM databasechangelog");

    new SpringApplicationBuilder(FixtureApplication.class)
        .web(WebApplicationType.NONE)
        .run(
            "--spring.datasource.url=" + database.url(),
            "--spring.datasource.username=" + database.username(),
            "--spring.datasource.password=" + database.password())
        .close();

    assertThat(changes).isPositive();
    assertThat(count(database, "SELECT count(*) FROM databasechangelog")).isEqualTo(changes);
  }

  @Test
  void a_liquibase_url_in_the_default_environment_is_refused() {
    System.setProperty("spring.liquibase.url", "jdbc:postgresql://elsewhere/db");
    try {
      assertThatIllegalStateException()
          .isThrownBy(Mimeo::newDatabase)
          .withMessageStartingWith("spring.liquibase.url is set");
    } finally {
      System.clearProperty("spring.liquibase.url");
    }
  }
}
