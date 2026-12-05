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

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * The Postgres server a test run's databases live on: a container Mimeo started, or an external
 * server. Every method that touches the server is synchronized, so templates are never copied while
 * they are being created or migrated by another thread.
 */
public final class PostgresServer {

  private static final Pattern NAME = Pattern.compile("[a-z_][a-z0-9_]*");

  private final String adminUrl;
  private final String username;
  private final String password;

  /** The container Mimeo started, or null when the server is external. */
  private final PostgreSQLContainer container;

  private final List<String> templates = new ArrayList<>();
  private final List<String> copies = new ArrayList<>();

  private PostgresServer(
      String adminUrl, String username, String password, PostgreSQLContainer container) {
    this.adminUrl = adminUrl;
    this.username = username;
    this.password = password;
    this.container = container;
  }

  /**
   * Starts a container with the settings' image and connection limit. It serves the whole run, and
   * Ryuk removes it when the JVM exits.
   */
  public static PostgresServer container(ServerSettings settings) {
    var container = started(settings);
    return new PostgresServer(
        container.getJdbcUrl(), container.getUsername(), container.getPassword(), container);
  }

  /** A started container, handed to the caller; one that fails to start is closed at once. */
  private static PostgreSQLContainer started(ServerSettings settings) {
    var container =
        new PostgreSQLContainer(settings.image())
            .withCommand(
                "postgres",
                "-c",
                "fsync=off",
                "-c",
                "max_connections=" + settings.maxConnections());
    try {
      container.start();
    } catch (RuntimeException e) {
      container.close();
      throw e;
    }
    return container;
  }

  /** A server Mimeo did not start. */
  public static PostgresServer external(ServerSettings.External external) {
    return new PostgresServer(external.url(), external.username(), external.password(), null);
  }

  /** The JDBC URL of a database on this server: the admin URL with its database replaced. */
  public String urlOf(String database) {
    int query = adminUrl.indexOf('?');
    var base = query < 0 ? adminUrl : adminUrl.substring(0, query);
    var parameters = query < 0 ? "" : adminUrl.substring(query);
    return base.substring(0, base.lastIndexOf('/') + 1) + database + parameters;
  }

  public String username() {
    return username;
  }

  public String password() {
    return password;
  }

  /** Whether Mimeo did not start this server. */
  public boolean isExternal() {
    return container == null;
  }

  /** Creates an empty database, remembered as a template. */
  public synchronized void createDatabase(String name) {
    execute("CREATE DATABASE " + checked(name));
    templates.add(name);
  }

  /** Creates {@code copy} from {@code template}; the template must have no open connections. */
  public synchronized void copyDatabase(String template, String copy) {
    execute("CREATE DATABASE " + checked(copy) + " TEMPLATE " + checked(template));
    copies.add(copy);
  }

  /**
   * Drops every database this server object created, copies before templates, even those with open
   * connections. Tries them all; the first failure is thrown with the others suppressed.
   */
  public synchronized void dropCreatedDatabases() {
    var all = new ArrayList<String>(copies);
    all.addAll(templates);
    copies.clear();
    templates.clear();
    IllegalStateException failure = null;
    for (var name : all) {
      try {
        execute("DROP DATABASE IF EXISTS " + name + " WITH (FORCE)");
      } catch (IllegalStateException e) {
        if (failure == null) {
          failure = e;
        } else {
          failure.addSuppressed(e);
        }
      }
    }
    if (failure != null) {
      throw failure;
    }
  }

  private void execute(String sql) {
    try (Connection connection = DriverManager.getConnection(adminUrl, username, password);
        var statement = connection.createStatement()) {
      statement.execute(sql);
    } catch (SQLException e) {
      throw new IllegalStateException("Couldn't run \"" + sql + "\" on " + adminUrl, e);
    }
  }

  private static String checked(String name) {
    if (!NAME.matcher(name).matches()) {
      throw new IllegalArgumentException("Not a database name Mimeo creates: " + name);
    }
    return name;
  }
}
