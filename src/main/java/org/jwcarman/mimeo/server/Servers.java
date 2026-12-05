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

import java.util.function.Consumer;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

/** The one Postgres server of this JVM, started (or connected to) on first use. */
public final class Servers {

  private static final Log LOG = LogFactory.getLog(Servers.class);

  private Servers() {}

  /** This JVM's server. */
  public static PostgresServer server() {
    return Holder.SERVER;
  }

  /**
   * The server the settings name: a container Mimeo starts, or an external one whose databases a
   * shutdown hook, handed to {@code shutdownHooks}, drops.
   */
  static PostgresServer start(ServerSettings settings, Consumer<Thread> shutdownHooks) {
    if (settings.external().isEmpty()) {
      return PostgresServer.container(settings);
    }
    var server = PostgresServer.external(settings.external().get());
    // Shutdown hooks run in no fixed order, so contexts may still hold connections: the drop
    // forces.
    shutdownHooks.accept(new Thread(() -> dropQuietly(server), "mimeo-cleanup"));
    return server;
  }

  private static void dropQuietly(PostgresServer server) {
    try {
      server.dropCreatedDatabases();
    } catch (IllegalStateException e) {
      LOG.debug("Couldn't drop every database Mimeo created", e);
    }
  }

  private static final class Holder {
    static final PostgresServer SERVER =
        start(ServerSettings.load(), Runtime.getRuntime()::addShutdownHook);
  }
}
