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

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.SortedMap;
import java.util.TreeMap;

import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.EnumerablePropertySource;

/**
 * What makes two migration setups the same: the active profiles, and every property that changes
 * what the migrations do ({@code spring.liquibase.*} and the prefixes migration libraries list in
 * {@code META-INF/mimeo/template-key-prefixes}). Contexts with equal keys share a template.
 *
 * @param activeProfiles the active profiles, sorted
 * @param properties the migration properties and their resolved values
 */
public record TemplateKey(List<String> activeProfiles, SortedMap<String, String> properties) {

  static final String PREFIXES = "META-INF/mimeo/template-key-prefixes";

  public TemplateKey {
    activeProfiles = List.copyOf(activeProfiles);
    properties = Collections.unmodifiableSortedMap(new TreeMap<>(properties));
  }

  /** The key of an environment. */
  public static TemplateKey of(ConfigurableEnvironment environment) {
    var prefixes = new ArrayList<String>();
    prefixes.add("spring.liquibase.");
    prefixes.addAll(contributedPrefixes());
    var properties = new TreeMap<String, String>();
    for (var source : environment.getPropertySources()) {
      if (source instanceof EnumerablePropertySource<?> enumerable) {
        for (var name : enumerable.getPropertyNames()) {
          if (prefixes.stream().anyMatch(name::startsWith)) {
            properties.put(name, environment.getProperty(name));
          }
        }
      }
    }
    var profiles = Arrays.stream(environment.getActiveProfiles()).sorted().toList();
    return new TemplateKey(profiles, properties);
  }

  private static List<String> contributedPrefixes() {
    var prefixes = new ArrayList<String>();
    try {
      var resources = Thread.currentThread().getContextClassLoader().getResources(PREFIXES);
      while (resources.hasMoreElements()) {
        prefixes.addAll(read(resources.nextElement()));
      }
    } catch (IOException e) {
      throw new UncheckedIOException("Couldn't read " + PREFIXES, e);
    }
    return prefixes;
  }

  private static List<String> read(URL url) throws IOException {
    try (var reader =
        new BufferedReader(new InputStreamReader(url.openStream(), StandardCharsets.UTF_8))) {
      return reader
          .lines()
          .map(String::strip)
          .filter(line -> !line.isEmpty() && !line.startsWith("#"))
          .toList();
    }
  }
}
