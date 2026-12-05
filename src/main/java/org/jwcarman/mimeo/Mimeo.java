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

import org.jwcarman.mimeo.server.Servers;
import org.jwcarman.mimeo.template.DefaultEnvironment;
import org.jwcarman.mimeo.template.Templates;

/** Migrated databases for tests that start the application themselves. */
public final class Mimeo {

  private Mimeo() {}

  /**
   * A database on the shared server, as a test connects to it.
   *
   * @param url its JDBC URL
   * @param username the user
   * @param password the user's password
   */
  public record Database(String url, String username, String password) {}

  /**
   * A new copy of the template built from the default environment: the class path's {@code
   * application.*} files, system properties and environment variables, with no profiles. Pass its
   * coordinates as {@code spring.datasource.*} arguments when starting the application.
   */
  public static Database newDatabase() {
    var copy = Templates.copyOf(DefaultEnvironment.create());
    var server = Servers.server();
    return new Database(server.urlOf(copy), server.username(), server.password());
  }
}
