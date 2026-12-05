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

import java.util.Map;

import org.jwcarman.mimeo.MigrationAutoConfiguration;
import org.jwcarman.mimeo.server.PostgresServer;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

/**
 * Migrates a template database the way the application migrates its own: with the test context's
 * settings and the application's own migration auto-configurations.
 *
 * <p>It refreshes a plain application context, not a {@code SpringApplication}: that would run
 * every listener in {@code spring.factories}, re-initialising logging while the test context starts
 * and loading the configuration again. The test context's environment already holds the loaded
 * configuration.
 */
final class TemplateBuilder {

  /** Boot's view over the other property sources: re-attached, never copied. */
  private static final String ATTACHED = "configurationProperties";

  private TemplateBuilder() {}

  /** Runs the migrations against {@code template} and closes every connection they opened. */
  static void migrate(PostgresServer server, String template, ConfigurableEnvironment source) {
    try (var context = new AnnotationConfigApplicationContext()) {
      context.setEnvironment(environment(server, template, source));
      context.register(Migrations.class);
      context.refresh();
    }
  }

  private static ConfigurableEnvironment environment(
      PostgresServer server, String template, ConfigurableEnvironment source) {
    var environment = new StandardEnvironment();
    var sources = environment.getPropertySources();
    sources.forEach(existing -> sources.remove(existing.getName()));
    source.getPropertySources().stream()
        .filter(existing -> !ATTACHED.equals(existing.getName()))
        .forEach(sources::addLast);
    sources.addFirst(
        new MapPropertySource(
            "mimeo-template",
            Map.of(
                "spring.datasource.url", server.urlOf(template),
                "spring.datasource.username", server.username(),
                "spring.datasource.password", server.password())));
    environment.setActiveProfiles(source.getActiveProfiles());
    environment.setDefaultProfiles(source.getDefaultProfiles());
    ConfigurationPropertySources.attach(environment);
    return environment;
  }

  @MigrationAutoConfiguration
  static class Migrations {}
}
