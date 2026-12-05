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

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

import javax.sql.DataSource;

import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator.ReplaceUnderscores;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.jwcarman.mimeo.MimeoDatabase;
import org.jwcarman.mimeo.fixture.FixtureApplication;
import org.springframework.boot.jdbc.test.autoconfigure.JdbcTest;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.annotation.DirtiesContext.HierarchyMode;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestContextManager;
import org.springframework.test.context.TestPropertySource;

import com.zaxxer.hikari.HikariDataSource;

/**
 * Loads the contexts of fixture classes (never run as tests themselves) the way the Spring
 * TestContext Framework does, through its shared context cache.
 */
@DisplayNameGeneration(ReplaceUnderscores.class)
class MimeoDatabaseIT {

  private static final String DATABASE = "mimeo_[0-9a-f]{12}";

  private static ApplicationContext context(Class<?> fixture) {
    return new TestContextManager(fixture).getTestContext().getApplicationContext();
  }

  private static String url(Class<?> fixture) {
    return context(fixture).getEnvironment().getProperty("spring.datasource.url");
  }

  private static String database(Class<?> fixture) {
    var url = url(fixture).split("\\?")[0];
    return url.substring(url.lastIndexOf('/') + 1);
  }

  private static HikariDataSource pool(Class<?> fixture) {
    return (HikariDataSource) context(fixture).getBean(DataSource.class);
  }

  @SpringBootTest(classes = FixtureApplication.class)
  @MimeoDatabase
  static class Annotated {}

  @SpringBootTest(classes = FixtureApplication.class)
  @MimeoDatabase
  static class SameAsAnnotated {}

  @SpringBootTest(classes = FixtureApplication.class)
  @MimeoDatabase
  @TestPropertySource(properties = "spring.datasource.hikari.maximum-pool-size=7")
  static class OwnPoolSize {}

  @SpringBootTest(classes = FixtureApplication.class)
  @MimeoDatabase
  @TestPropertySource(properties = "fixture.marker=dirtied")
  static class Dirtied {}

  @SpringBootTest(classes = FixtureApplication.class)
  @MimeoDatabase
  @TestPropertySource(properties = "fixture.marker=base")
  static class Base {}

  @TestPropertySource(properties = "fixture.marker=subclass")
  static class Subclass extends Base {}

  @Retention(RetentionPolicy.RUNTIME)
  @SpringBootTest(classes = FixtureApplication.class)
  @MimeoDatabase
  @interface FixtureTest {}

  @FixtureTest
  @TestPropertySource(properties = "fixture.marker=meta")
  static class MetaAnnotated {}

  @SpringBootTest(classes = FixtureApplication.class)
  @MimeoDatabase
  @TestPropertySource(properties = "fixture.marker=enclosing")
  static class Enclosing {
    class Inner {}
  }

  @SpringBootTest(
      classes = FixtureApplication.class,
      properties = {"spring.main.lazy-initialization=true", "spring.liquibase.enabled=false"})
  static class Unannotated {}

  @JdbcTest
  @ContextConfiguration(classes = FixtureApplication.class)
  @MimeoDatabase
  static class Slice {}

  @Nested
  class An_annotated_context {

    @Test
    void runs_on_a_mimeo_copy() {
      assertThat(database(Annotated.class)).matches(DATABASE);
    }

    @Test
    void the_application_keeps_its_hikari_pool() {
      assertThat(context(Annotated.class).getBean(DataSource.class))
          .isInstanceOf(HikariDataSource.class);
    }

    @Test
    void the_pool_defaults_to_four_connections_and_no_idle() {
      assertThat(pool(Annotated.class).getMaximumPoolSize()).isEqualTo(4);
      assertThat(pool(Annotated.class).getMinimumIdle()).isZero();
    }

    @Test
    void the_projects_own_pool_size_wins() {
      assertThat(pool(OwnPoolSize.class).getMaximumPoolSize()).isEqualTo(7);
    }
  }

  @Nested
  class Contexts {

    @Test
    void two_classes_with_the_same_configuration_share_one_context_and_database() {
      assertThat(context(SameAsAnnotated.class)).isSameAs(context(Annotated.class));
    }

    @Test
    void two_classes_with_different_configuration_get_different_databases() {
      assertThat(database(OwnPoolSize.class)).isNotEqualTo(database(Annotated.class));
    }

    @Test
    void dirties_context_gives_a_new_database() {
      var manager = new TestContextManager(Dirtied.class);
      var before = database(Dirtied.class);

      manager.getTestContext().markApplicationContextDirty(HierarchyMode.EXHAUSTIVE);

      assertThat(database(Dirtied.class)).matches(DATABASE).isNotEqualTo(before);
    }
  }

  @Nested
  class Finding_the_annotation {

    @Test
    void on_a_superclass() {
      assertThat(database(Subclass.class)).matches(DATABASE);
    }

    @Test
    void on_a_meta_annotation() {
      assertThat(database(MetaAnnotated.class)).matches(DATABASE);
    }

    @Test
    void on_the_enclosing_class_of_a_nested_class() {
      assertThat(database(Enclosing.Inner.class)).matches(DATABASE);
    }
  }

  @Nested
  class A_test_slice {

    @Test
    void keeps_mimeos_database_instead_of_an_embedded_one() {
      assertThat(database(Slice.class)).matches(DATABASE);
      assertThat(context(Slice.class).getBean(DataSource.class))
          .isInstanceOf(HikariDataSource.class);
    }
  }

  @Nested
  class An_unannotated_context {

    @Test
    void keeps_its_own_datasource_url() {
      assertThat(url(Unannotated.class)).isEqualTo("jdbc:postgresql://localhost:1/unused");
    }
  }
}
