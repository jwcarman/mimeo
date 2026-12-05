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

import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator.ReplaceUnderscores;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

@DisplayNameGeneration(ReplaceUnderscores.class)
class TemplateKeyTest {

  private static MockEnvironment environment() {
    return new MockEnvironment()
        .withProperty("spring.liquibase.change-log", "classpath:db/changelog/fixture.yaml")
        .withProperty("spring.liquibase.contexts", "default");
  }

  @Test
  void equal_settings_give_equal_keys() {
    assertThat(TemplateKey.of(environment())).isEqualTo(TemplateKey.of(environment()));
  }

  @Test
  void a_different_liquibase_context_gives_a_different_key() {
    var other = environment().withProperty("spring.liquibase.contexts", "default,extra");

    assertThat(TemplateKey.of(other)).isNotEqualTo(TemplateKey.of(environment()));
  }

  @Test
  void a_different_profile_gives_a_different_key() {
    var other = environment();
    other.setActiveProfiles("broken");

    assertThat(TemplateKey.of(other)).isNotEqualTo(TemplateKey.of(environment()));
  }

  @Test
  void an_unrelated_property_does_not_change_the_key() {
    var other = environment().withProperty("server.port", "1234");

    assertThat(TemplateKey.of(other)).isEqualTo(TemplateKey.of(environment()));
  }

  @Test
  void a_prefix_a_library_contributes_changes_the_key() {
    var other = environment().withProperty("fake.library.schema", "elsewhere");

    assertThat(TemplateKey.of(other)).isNotEqualTo(TemplateKey.of(environment()));
  }
}
