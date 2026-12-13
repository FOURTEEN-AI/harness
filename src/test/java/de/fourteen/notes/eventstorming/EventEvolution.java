package de.fourteen.notes.eventstorming;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Events change only additively: a new field is optional, nothing is removed, renamed or changed in
 * type. A break needs a migration of the outbox in the same pull request, a file under {@link
 * #MIGRATIONS}. Not part of {@code ./gradlew build}, because it depends on the git state: {@code
 * ./gradlew eventEvolutionCheck} compares the model with the base branch ({@code origin/main}, or
 * {@code EVOLUTION_BASE}).
 */
public final class EventEvolution {

    static final Path MIGRATIONS = Path.of("src/main/resources/outbox-migrations");

    private static final String CHECK = "Event evolution";

    private EventEvolution() {}

    /** The breaking changes from the model of the base branch to the model of the branch. */
    public static List<Violation> breaks(Model base, Model head) {
        List<Violation> breaks = new ArrayList<>();
        for (Model.Event old : base.events()) {
            Optional<Model.Event> now = head.event(old.name());
            if (now.isEmpty()) {
                breaks.add(
                        violation(
                                old.name(),
                                "the event is removed or renamed; consumers and entries of the"
                                        + " outbox still carry it"));
                continue;
            }
            for (Model.Field field : old.payload()) {
                Optional<Model.Field> same =
                        now.get().payload().stream()
                                .filter(f -> f.name().equals(field.name()))
                                .findFirst();
                if (same.isEmpty()) {
                    breaks.add(
                            violation(old.name(), "the field '" + field.name() + "' is removed"));
                } else if (!same.get().type().equals(field.type())) {
                    breaks.add(
                            violation(
                                    old.name(),
                                    "the type of '"
                                            + field.name()
                                            + "' changes from "
                                            + field.type()
                                            + " to "
                                            + same.get().type()));
                } else if (field.optional() && !same.get().optional()) {
                    breaks.add(
                            violation(
                                    old.name(),
                                    "the field '"
                                            + field.name()
                                            + "' was optional, now it is required"));
                }
            }
            for (Model.Field field : now.get().payload()) {
                boolean known = old.payload().stream().anyMatch(f -> f.name().equals(field.name()));
                if (!known && !field.optional()) {
                    breaks.add(
                            violation(
                                    old.name(),
                                    "the new field '"
                                            + field.name()
                                            + "' is required: a new field is optional (optional:"
                                            + " true, @Nullable)"));
                }
            }
        }
        return breaks;
    }

    private static Violation violation(String event, String text) {
        return new Violation(
                CHECK,
                "event " + event,
                "-",
                Violation.MODEL,
                text
                        + "; or add a migration of the outbox under "
                        + MIGRATIONS
                        + " in this pull request");
    }

    /**
     * Usage: {@code EventEvolution <model.yaml> [base ref]}. Exit code 1 on a break without a
     * migration of the outbox.
     */
    public static void main(String[] args) throws IOException, InterruptedException {
        Path file = Path.of(args[0]);
        String ref =
                args.length > 1
                        ? args[1]
                        : System.getenv().getOrDefault("EVOLUTION_BASE", "origin/main");
        Optional<String> baseText = git("show", ref + ":" + file);
        if (baseText.isEmpty()) {
            System.out.println(
                    "Event evolution: "
                            + file
                            + " is new against "
                            + ref
                            + ", nothing to compare.");
            return;
        }
        Path baseFile = Files.createTempFile("base", ".yaml");
        Files.writeString(baseFile, baseText.get(), StandardCharsets.UTF_8);
        List<Violation> breaks = breaks(ModelLoader.load(baseFile), ModelLoader.load(file));
        if (breaks.isEmpty()) {
            System.out.println("Event evolution: only additive changes against " + ref + ".");
            return;
        }
        breaks.forEach(System.out::println);
        if (hasMigration(ref)) {
            System.out.println(
                    "Event evolution: "
                            + breaks.size()
                            + " break(s), accepted: this pull request has a migration of the outbox.");
            return;
        }
        System.out.println(
                "Event evolution: "
                        + breaks.size()
                        + " break(s) without a migration of the outbox.");
        System.exit(1);
    }

    /** A new file under the migrations folder, against the merge base with the base branch. */
    private static boolean hasMigration(String ref) throws IOException, InterruptedException {
        String mergeBase = git("merge-base", "HEAD", ref).orElse(ref).trim();
        String added =
                git(
                                "diff",
                                "--name-only",
                                "--diff-filter=A",
                                mergeBase,
                                "--",
                                MIGRATIONS.toString())
                        .orElse("");
        String untracked =
                git("ls-files", "--others", "--exclude-standard", MIGRATIONS.toString()).orElse("");
        return !added.isBlank() || !untracked.isBlank();
    }

    private static Optional<String> git(String... args) throws IOException, InterruptedException {
        List<String> command = new ArrayList<>(List.of("git"));
        command.addAll(List.of(args));
        Process process = new ProcessBuilder(command).redirectErrorStream(false).start();
        String out = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        process.getErrorStream().readAllBytes();
        return process.waitFor() == 0 ? Optional.of(out) : Optional.empty();
    }
}
