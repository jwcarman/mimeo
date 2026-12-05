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
package org.jwcarman.mimeo.template;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator.ReplaceUnderscores;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.jwcarman.mimeo.fixture.FixtureApplication;
import org.jwcarman.mimeo.server.DatabaseNames;
import org.jwcarman.mimeo.server.Servers;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.context.config.ConfigDataEnvironmentPostProcessor;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

@DisplayNameGeneration(ReplaceUnderscores.class)
@ExtendWith(OutputCaptureExtension.class)
class TemplatesIT {

  /**
   * The environment a test context of the fixture application would have, with these properties on
   * top. Each call gets its own Liquibase parameter, so each test builds its own template.
   */
  private static ConfigurableEnvironment environment(String... keysAndValues) {
    var properties = new HashMap<String, Object>();
    properties.put("spring.liquibase.parameters.test", UUID.randomUUID().toString());
    for (int i = 0; i < keysAndValues.length; i += 2) {
      properties.put(keysAndValues[i], keysAndValues[i + 1]);
    }
    var environment = new StandardEnvironment();
    environment.getPropertySources().addFirst(new MapPropertySource("test", properties));
    ConfigDataEnvironmentPostProcessor.applyTo(environment);
    return environment;
  }

  private static List<String> query(String database, String sql) throws SQLException {
    var server = Servers.server();
    try (var connection =
            DriverManager.getConnection(
                server.urlOf(database), server.username(), server.password());
        var rows = connection.createStatement().executeQuery(sql)) {
      var values = new ArrayList<String>();
      while (rows.next()) {
        values.add(rows.getString(1));
      }
      return values;
    }
  }

  private static List<String> tables(String database) throws SQLException {
    return query(
        database, "SELECT table_name FROM information_schema.tables WHERE table_schema = 'public'");
  }

  private static List<String> changelogFiles(String database) throws SQLException {
    return query(database, "SELECT filename FROM databasechangelog ORDER BY orderexecuted");
  }

  private static long templates() throws SQLException {
    var server = Servers.server();
    try (var connection =
            DriverManager.getConnection(
                server.urlOf("postgres"), server.username(), server.password());
        var rows =
            connection
                .createStatement()
                .executeQuery("SELECT count(*) FROM pg_database WHERE datname LIKE 'mimeo_t_%'")) {
      rows.next();
      return rows.getLong(1);
    }
  }

  @Test
  void the_copy_has_the_applications_and_the_librarys_tables() throws SQLException {
    var copy = Templates.copyOf(environment());

    assertThat(tables(copy)).contains("greeting", "library_table").doesNotContain("extra");
  }

  @Test
  void the_copy_records_the_changelog_paths_the_application_records() throws SQLException {
    var server = Servers.server();
    var empty = DatabaseNames.template();
    server.createDatabase(empty);
    new SpringApplicationBuilder(FixtureApplication.class)
        .web(WebApplicationType.NONE)
        .run(
            "--spring.datasource.url=" + server.urlOf(empty),
            "--spring.datasource.username=" + server.username(),
            "--spring.datasource.password=" + server.password())
        .close();

    var copy = Templates.copyOf(environment());

    assertThat(changelogFiles(copy)).isNotEmpty().isEqualTo(changelogFiles(empty));
  }

  @Test
  void two_copies_back_to_back_both_succeed() throws SQLException {
    var environment = environment();

    var first = Templates.copyOf(environment);
    var second = Templates.copyOf(environment);

    assertThat(first).isNotEqualTo(second);
    assertThat(tables(second)).contains("greeting");
  }

  @Test
  void the_same_settings_reuse_the_template() throws SQLException {
    var environment = environment();
    var before = templates();

    Templates.copyOf(environment);
    Templates.copyOf(environment);

    assertThat(templates()).isEqualTo(before + 1);
  }

  @Test
  void a_liquibase_context_gets_its_own_template() throws SQLException {
    var copy = Templates.copyOf(environment("spring.liquibase.contexts", "default,extra"));

    assertThat(tables(copy)).contains("greeting", "extra");
  }

  @Test
  void a_failed_template_fails_every_request_with_the_same_cause() {
    var environment = environment("spring.profiles.active", "broken");

    var first = catchThrowable(() -> Templates.copyOf(environment));
    var second = catchThrowable(() -> Templates.copyOf(environment));

    assertThat(first)
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("Couldn't build the Mimeo template database");
    assertThat(second).isInstanceOf(IllegalStateException.class);
    assertThat(second.getCause()).isNotNull().isSameAs(first.getCause());
  }

  @Test
  void building_a_template_logs_no_warnings(CapturedOutput output) {
    Templates.copyOf(environment());

    assertThat(output.getAll()).doesNotContain(" WARN ");
  }
}
