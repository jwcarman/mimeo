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

import java.util.HashMap;
import java.util.Map;

import org.jwcarman.mimeo.server.DatabaseNames;
import org.jwcarman.mimeo.server.PostgresServer;
import org.jwcarman.mimeo.server.Servers;
import org.springframework.core.env.ConfigurableEnvironment;

/**
 * The templates of this JVM, one per {@link TemplateKey}, built on first use. A template that fails
 * to build fails every later request the same way, with the same cause, rather than being built
 * again for every context.
 */
public final class Templates {

  private static final Map<TemplateKey, Built> TEMPLATES = new HashMap<>();

  private Templates() {}

  /** A new copy of the template for this environment's migration setup: its database name. */
  public static synchronized String copyOf(ConfigurableEnvironment environment) {
    var server = Servers.server();
    var key = TemplateKey.of(environment);
    var built = TEMPLATES.computeIfAbsent(key, k -> build(server, environment));
    if (built.failure() != null) {
      throw new IllegalStateException(
          "Couldn't build the Mimeo template database for " + key, built.failure());
    }
    var copy = DatabaseNames.copy();
    server.copyDatabase(built.name(), copy);
    return copy;
  }

  private static Built build(PostgresServer server, ConfigurableEnvironment environment) {
    var name = DatabaseNames.template();
    try {
      server.createDatabase(name);
      TemplateBuilder.migrate(server, name, environment);
      return new Built(name, null);
    } catch (RuntimeException e) {
      return new Built(name, e);
    }
  }

  private record Built(String name, RuntimeException failure) {}
}
