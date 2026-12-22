package de.fourteen.notes;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The PostgreSQL image of the tests: the one {@code FROM} line of {@code infra/postgres/Dockerfile}
 * that compose.yaml and the scripts of infra/ read as well. {@code production} holds the major
 * version that production is to run.
 */
public final class PostgresImage {

    private static final Path DOCKERFILE = Path.of("infra/postgres/Dockerfile");
    private static final Path PRODUCTION = Path.of("infra/postgres/production");
    private static final Pattern FROM = Pattern.compile("^FROM (\\S+)$", Pattern.MULTILINE);

    private PostgresImage() {}

    /** The image name, for example {@code postgres:18-alpine}. */
    public static String name() {
        Matcher from = FROM.matcher(read(DOCKERFILE));
        if (!from.find()) {
            throw new IllegalStateException("no FROM line in " + DOCKERFILE);
        }
        return from.group(1);
    }

    /** The major version of the image, for example 18. */
    public static int major() {
        return major(name());
    }

    static int major(String image) {
        Matcher tag = Pattern.compile("^postgres:(\\d+)").matcher(image);
        if (!tag.find()) {
            throw new IllegalArgumentException(
                    "not a postgres image with a major version: " + image);
        }
        return Integer.parseInt(tag.group(1));
    }

    /** The major version that production is to run (infra/reconcile.sh upgrades it). */
    public static int production() {
        return Integer.parseInt(read(PRODUCTION).strip());
    }

    private static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
