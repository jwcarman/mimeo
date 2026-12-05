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
package org.jwcarman.mimeo.context;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.DriverManager;
import java.sql.SQLException;

import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator.ReplaceUnderscores;
import org.junit.jupiter.api.Test;
import org.jwcarman.mimeo.MimeoDatabase;
import org.jwcarman.mimeo.fixture.FixtureApplication;
import org.jwcarman.mimeo.server.Servers;
import org.springframework.boot.jdbc.autoconfigure.JdbcConnectionDetails;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.TestContextManager;

@DisplayNameGeneration(ReplaceUnderscores.class)
class ConflictingSettingsIT {

  private static ApplicationContext context(Class<?> fixture) {
    return new TestContextManager(fixture).getTestContext().getApplicationContext();
  }

  private static long copies() throws SQLException {
    var server = Servers.server();
    try (var connection =
            DriverManager.getConnection(
                server.urlOf("postgres"), server.username(), server.password());
        var rows =
            connection
                .createStatement()
                .executeQuery(
                    "SELECT count(*) FROM pg_database"
                        + " WHERE datname LIKE 'mimeo\\_%' AND datname NOT LIKE 'mimeo\\_t\\_%'")) {
      rows.next();
      return rows.getLong(1);
    }
  }

  @SpringBootTest(
      classes = FixtureApplication.class,
      properties = "spring.liquibase.url=jdbc:postgresql://elsewhere/db")
  @MimeoDatabase
  static class LiquibaseUrl {}

  @SpringBootTest(classes = FixtureApplication.class, properties = "spring.liquibase.user=other")
  @MimeoDatabase
  static class LiquibaseUser {}

  @TestConfiguration(proxyBeanMethods = false)
  static class ConnectionDetailsConfiguration {

    @Bean
    JdbcConnectionDetails elsewhere() {
      return new JdbcConnectionDetails() {
        @Override
        public String getUsername() {
          return "other";
        }

        @Override
        public String getPassword() {
          return "other";
        }

        @Override
        public String getJdbcUrl() {
          return "jdbc:postgresql://elsewhere/db";
        }
      };
    }
  }

  @SpringBootTest(classes = {FixtureApplication.class, ConnectionDetailsConfiguration.class})
  @MimeoDatabase
  static class ConnectionDetails {}

  @SpringBootTest(classes = FixtureApplication.class, properties = "fixture.marker=plain")
  @MimeoDatabase
  static class Plain {}

  @SpringBootTest(classes = FixtureApplication.class, properties = "fixture.marker=aot")
  @MimeoDatabase
  static class Aot {}

  @SpringBootTest(classes = FixtureApplication.class, properties = "spring.liquibase.password=x")
  @MimeoDatabase
  static class LiquibasePassword {}

  @Test
  void a_liquibase_url_is_refused() {
    assertThatThrownBy(() -> context(LiquibaseUrl.class))
        .rootCause()
        .hasMessageContaining("spring.liquibase.url");
  }

  @Test
  void a_liquibase_user_is_refused() {
    assertThatThrownBy(() -> context(LiquibaseUser.class))
        .rootCause()
        .hasMessageContaining("spring.liquibase.user");
  }

  @Test
  void a_connection_details_bean_is_refused() {
    assertThatThrownBy(() -> context(ConnectionDetails.class))
        .rootCause()
        .hasMessageContaining("JdbcConnectionDetails")
        .hasMessageContaining("elsewhere");
  }

  @Test
  void boots_own_connection_details_are_fine() {
    assertThat(context(Plain.class).getBean(JdbcConnectionDetails.class).getJdbcUrl())
        .contains("/mimeo_");
  }

  @Test
  void aot_processing_is_refused() {
    System.setProperty("spring.aot.processing", "true");
    try {
      assertThatThrownBy(() -> context(Aot.class)).rootCause().hasMessageContaining("Spring AOT");
    } finally {
      System.clearProperty("spring.aot.processing");
    }
  }

  @Test
  void a_refused_context_creates_no_database() throws SQLException {
    var before = copies();

    assertThatThrownBy(() -> context(LiquibasePassword.class))
        .rootCause()
        .hasMessageContaining("spring.liquibase.password");

    assertThat(copies()).isEqualTo(before);
  }
}
