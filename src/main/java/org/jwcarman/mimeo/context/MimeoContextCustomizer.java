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

import java.util.Map;

import org.jwcarman.mimeo.server.Servers;
import org.jwcarman.mimeo.template.Templates;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.MapPropertySource;
import org.springframework.test.context.ContextCustomizer;
import org.springframework.test.context.MergedContextConfiguration;

/**
 * Points a test context at a new copy of its template: the copy's coordinates go first, above every
 * other setting, and the pool defaults last, below the project's own.
 *
 * <p>All instances are equal, so it never splits Spring's context cache: test classes that would
 * share a context still do, and share its database. The copy is made when Spring builds the
 * context, so a context rebuilt after {@code @DirtiesContext} gets a new one.
 */
final class MimeoContextCustomizer implements ContextCustomizer {

  @Override
  public void customizeContext(
      ConfigurableApplicationContext context, MergedContextConfiguration configuration) {
    var environment = context.getEnvironment();
    ConflictingSettings.checkAot();
    context.addBeanFactoryPostProcessor(ConflictingSettings.connectionDetailsCheck());
    var copy = Templates.copyOf(environment);
    var server = Servers.server();
    var sources = environment.getPropertySources();
    sources.addFirst(
        new MapPropertySource(
            "mimeo",
            Map.of(
                "spring.datasource.url", server.urlOf(copy),
                "spring.datasource.username", server.username(),
                "spring.datasource.password", server.password())));
    sources.addLast(
        new MapPropertySource(
            "mimeo-defaults",
            Map.of(
                "spring.datasource.hikari.maximum-pool-size", "4",
                "spring.datasource.hikari.minimum-idle", "0",
                // Test slices (@JdbcTest, @DataJpaTest) would otherwise swap the copy for an
                // embedded database; an explicit @AutoConfigureTestDatabase(replace = ...) still
                // wins.
                "spring.test.database.replace", "none")));
  }

  @Override
  public boolean equals(Object other) {
    return other instanceof MimeoContextCustomizer;
  }

  @Override
  public int hashCode() {
    return MimeoContextCustomizer.class.hashCode();
  }
}
