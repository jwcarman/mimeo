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

import java.util.HashSet;

import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator.ReplaceUnderscores;
import org.junit.jupiter.api.Test;

@DisplayNameGeneration(ReplaceUnderscores.class)
class DatabaseNamesTest {

  @Test
  void template_names_are_mimeo_t_and_twelve_hex() {
    assertThat(DatabaseNames.template()).matches("mimeo_t_[0-9a-f]{12}");
  }

  @Test
  void copy_names_are_mimeo_and_twelve_hex() {
    assertThat(DatabaseNames.copy()).matches("mimeo_[0-9a-f]{12}");
  }

  @Test
  void names_do_not_repeat() {
    var names = new HashSet<String>();
    for (int i = 0; i < 1000; i++) {
      names.add(DatabaseNames.copy());
    }
    assertThat(names).hasSize(1000);
  }
}
