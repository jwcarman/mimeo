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

import java.util.List;

import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.boot.jdbc.autoconfigure.JdbcConnectionDetails;
import org.springframework.core.env.Environment;

/**
 * Setups Mimeo can't serve, refused with a message naming the setting rather than left to send the
 * application, or its Liquibase, somewhere other than its copy.
 */
final class ConflictingSettings {

  private static final List<String> LIQUIBASE_CONNECTION =
      List.of("spring.liquibase.url", "spring.liquibase.user", "spring.liquibase.password");

  /** Boot's own connection details, read from {@code spring.datasource.*}: not public. */
  private static final String PROPERTIES_CONNECTION_DETAILS =
      "org.springframework.boot.jdbc.autoconfigure.PropertiesJdbcConnectionDetails";

  private ConflictingSettings() {}

  /** Refuses a Liquibase that connects on its own. */
  static void checkProperties(Environment environment) {
    for (var property : LIQUIBASE_CONNECTION) {
      if (environment.containsProperty(property)) {
        throw new IllegalStateException(
            property
                + " is set, so Liquibase would not migrate the database Mimeo gives this test"
                + " context. Remove it from the test's settings, or the context's @MimeoDatabase.");
      }
    }
  }

  /**
   * Refuses Spring AOT test processing: a context built at build time would lose the database Mimeo
   * set for it. (At run time, Spring loads processed contexts without context customizers, and
   * refuses unprocessed ones itself.)
   */
  static void checkAot() {
    if (Boolean.getBoolean("spring.aot.processing")) {
      throw new IllegalStateException(
          "Mimeo doesn't support Spring AOT test contexts: run these tests on the JVM without AOT.");
    }
  }

  /** Refuses connection details other than Boot's own, which read {@code spring.datasource.*}. */
  static BeanFactoryPostProcessor connectionDetailsCheck() {
    return beanFactory -> {
      for (var name : beanFactory.getBeanNamesForType(JdbcConnectionDetails.class, true, false)) {
        var type = beanFactory.getType(name, false);
        if (type == null || !PROPERTIES_CONNECTION_DETAILS.equals(type.getName())) {
          throw new IllegalStateException(
              "The JdbcConnectionDetails bean '"
                  + name
                  + "' would connect the application somewhere other than the database Mimeo"
                  + " gives this test context. Remove it (or its @ServiceConnection), or the"
                  + " context's @MimeoDatabase.");
        }
      }
    };
  }
}
