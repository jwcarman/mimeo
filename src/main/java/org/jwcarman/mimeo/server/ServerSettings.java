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

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;

/**
 * The settings of the one Postgres server a test run uses. They are JVM-wide, so they come from
 * system properties, then environment variables, then {@code mimeo.properties} at the root of the
 * test class path: never from one test context's environment.
 *
 * @param image the Docker image of the container, when Mimeo starts one
 * @param maxConnections the container's {@code max_connections}
 * @param external the server to use instead of a container, if one is configured
 */
public record ServerSettings(String image, int maxConnections, Optional<External> external) {

  static final String URL_PROPERTY = "mimeo.server.url";
  static final String USERNAME_PROPERTY = "mimeo.server.username";
  static final String PASSWORD_PROPERTY = "mimeo.server.password";
  static final String IMAGE_PROPERTY = "mimeo.postgres.image";
  static final String MAX_CONNECTIONS_PROPERTY = "mimeo.postgres.max-connections";

  static final String DEFAULT_IMAGE = "postgres:17";
  static final int DEFAULT_MAX_CONNECTIONS = 200;

  private static final String FILE = "mimeo.properties";

  /**
   * A server Mimeo did not start.
   *
   * @param url a JDBC URL naming a database the user can connect to and create databases from
   * @param username the user
   * @param password the user's password
   */
  public record External(String url, String username, String password) {}

  /** The settings of this JVM. */
  public static ServerSettings load() {
    var systemProperties = new HashMap<String, String>();
    System.getProperties()
        .stringPropertyNames()
        .forEach(name -> systemProperties.put(name, System.getProperty(name)));
    return load(systemProperties, System.getenv(), file());
  }

  /** The settings the three sources give, the system properties first. */
  public static ServerSettings load(
      Map<String, String> systemProperties, Map<String, String> environment, Properties file) {
    var sources = new Sources(systemProperties, environment, file);
    var image = sources.get(IMAGE_PROPERTY).orElse(DEFAULT_IMAGE);
    var maxConnections =
        sources
            .get(MAX_CONNECTIONS_PROPERTY)
            .map(Integer::parseInt)
            .orElse(DEFAULT_MAX_CONNECTIONS);
    var external =
        sources
            .get(URL_PROPERTY)
            .map(
                url ->
                    new External(
                        url,
                        sources.required(USERNAME_PROPERTY),
                        sources.required(PASSWORD_PROPERTY)));
    return new ServerSettings(image, maxConnections, external);
  }

  private static Properties file() {
    var properties = new Properties();
    var loader = Thread.currentThread().getContextClassLoader();
    try (InputStream in = loader.getResourceAsStream(FILE)) {
      if (in != null) {
        properties.load(in);
      }
    } catch (IOException e) {
      throw new UncheckedIOException("Couldn't read " + FILE, e);
    }
    return properties;
  }

  private record Sources(
      Map<String, String> systemProperties, Map<String, String> environment, Properties file) {

    Optional<String> get(String key) {
      return nonBlank(systemProperties.get(key))
          .or(() -> nonBlank(environment.get(environmentName(key))))
          .or(() -> nonBlank(file.getProperty(key)));
    }

    String required(String key) {
      return get(key)
          .orElseThrow(
              () ->
                  new IllegalStateException(
                      key
                          + " (or "
                          + environmentName(key)
                          + ") must be set when "
                          + URL_PROPERTY
                          + " is set"));
    }

    private static String environmentName(String key) {
      return key.replace('.', '_').replace('-', '_').toUpperCase(Locale.ROOT);
    }

    private static Optional<String> nonBlank(String value) {
      return Optional.ofNullable(value).filter(v -> !v.isBlank());
    }
  }
}
