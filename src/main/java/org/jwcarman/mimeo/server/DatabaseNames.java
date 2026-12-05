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

import java.security.SecureRandom;
import java.util.HexFormat;

/**
 * Names for the databases Mimeo creates. They are generated, never taken from input, and random, so
 * several JVMs can share one server.
 */
public final class DatabaseNames {

  private static final SecureRandom RANDOM = new SecureRandom();

  private DatabaseNames() {}

  /** A new template name: {@code mimeo_t_} and twelve hex digits. */
  public static String template() {
    return "mimeo_t_" + randomHex();
  }

  /** A new copy name: {@code mimeo_} and twelve hex digits. */
  public static String copy() {
    return "mimeo_" + randomHex();
  }

  private static String randomHex() {
    var bytes = new byte[6];
    RANDOM.nextBytes(bytes);
    return HexFormat.of().formatHex(bytes);
  }
}
