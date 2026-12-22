package de.fourteen.notes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * The tests run on the PostgreSQL major version that production is to run. Dependabot proposes a
 * new version in infra/postgres/Dockerfile; the pull request is red here until
 * infra/postgres/production names the new major version too. After the merge infra/reconcile.sh
 * upgrades production to it (infra/postgres-upgrade.sh). The version is written in that Dockerfile
 * only.
 */
class PostgresVersionTest {

    @Test
    void the_image_of_the_tests_is_the_major_version_of_production() {
        assertThat(PostgresImage.major())
                .as(
                        "infra/postgres/Dockerfile names another PostgreSQL major version than"
                                + " infra/postgres/production: set it there too, the merge upgrades"
                                + " production (infra/postgres-upgrade.sh)")
                .isEqualTo(PostgresImage.production());
    }

    @Test
    void no_other_file_names_a_postgres_image() throws IOException {
        List<Path> files;
        try (Stream<Path> tracked =
                Stream.of("compose.yaml", "Dockerfile", ".github", "infra", "src/test/java")
                        .map(Path::of)
                        .filter(Files::exists)
                        .flatMap(PostgresVersionTest::walk)) {
            files = tracked.filter(Files::isRegularFile).toList();
        }
        for (Path file : files) {
            if (file.startsWith("infra/postgres")
                    || file.endsWith("PostgresVersionTest.java")
                    || file.endsWith("PostgresImage.java")) {
                continue;
            }
            assertThat(Files.readString(file))
                    .as("%s names a Postgres image: read infra/postgres/Dockerfile", file)
                    .doesNotContainPattern("postgres:\\d");
        }
    }

    @Test
    void the_major_version_is_the_number_after_the_colon() {
        assertThat(PostgresImage.major("postgres:19-alpine")).isEqualTo(19);
        assertThatThrownBy(() -> PostgresImage.major("postgres:alpine"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static Stream<Path> walk(Path path) {
        try {
            return Files.walk(path);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }
}
