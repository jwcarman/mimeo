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
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import java.util.Map;
import java.util.Optional;
import java.util.Properties;

import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator.ReplaceUnderscores;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@DisplayNameGeneration(ReplaceUnderscores.class)
class ServerSettingsTest {

  private static Properties file(String... keysAndValues) {
    var properties = new Properties();
    for (int i = 0; i < keysAndValues.length; i += 2) {
      properties.setProperty(keysAndValues[i], keysAndValues[i + 1]);
    }
    return properties;
  }

  @Nested
  class When_nothing_is_set {

    @Test
    void uses_postgres_17_with_200_connections_and_a_container() {
      var settings = ServerSettings.load(Map.of(), Map.of(), new Properties());

      assertThat(settings.image()).isEqualTo("postgres:17");
      assertThat(settings.maxConnections()).isEqualTo(200);
      assertThat(settings.external()).isEmpty();
    }
  }

  @Nested
  class When_the_server_is_set {

    @Test
    void system_property_beats_environment_beats_file() {
      var settings =
          ServerSettings.load(
              Map.of(
                  "mimeo.server.url", "jdbc:postgresql://system/db", "mimeo.postgres.image", "a"),
              Map.of(
                  "MIMEO_SERVER_URL", "jdbc:postgresql://env/db",
                  "MIMEO_SERVER_USERNAME", "env-user",
                  "MIMEO_POSTGRES_IMAGE", "b"),
              file(
                  "mimeo.server.url", "jdbc:postgresql://file/db",
                  "mimeo.server.username", "file-user",
                  "mimeo.server.password", "file-password",
                  "mimeo.postgres.image", "c"));

      assertThat(settings.external())
          .contains(
              new ServerSettings.External(
                  "jdbc:postgresql://system/db", "env-user", "file-password"));
      assertThat(settings.image()).isEqualTo("a");
    }

    @Test
    void environment_names_are_upper_snake_case() {
      var settings =
          ServerSettings.load(
              Map.of(),
              Map.of(
                  "MIMEO_SERVER_URL", "jdbc:postgresql://env/db",
                  "MIMEO_SERVER_USERNAME", "user",
                  "MIMEO_SERVER_PASSWORD", "secret",
                  "MIMEO_POSTGRES_IMAGE", "postgres:16",
                  "MIMEO_POSTGRES_MAX_CONNECTIONS", "300"),
              new Properties());

      assertThat(settings)
          .isEqualTo(
              new ServerSettings(
                  "postgres:16",
                  300,
                  Optional.of(
                      new ServerSettings.External("jdbc:postgresql://env/db", "user", "secret"))));
    }

    @Test
    void a_url_without_username_or_password_fails() {
      assertThatIllegalStateException()
          .isThrownBy(
              () ->
                  ServerSettings.load(
                      Map.of("mimeo.server.url", "jdbc:postgresql://h/db"),
                      Map.of(),
                      new Properties()))
          .withMessageContaining("mimeo.server.username");
    }

    @Test
    void a_blank_url_means_no_external_server() {
      var settings =
          ServerSettings.load(Map.of("mimeo.server.url", "  "), Map.of(), new Properties());

      assertThat(settings.external()).isEmpty();
    }
  }
}
