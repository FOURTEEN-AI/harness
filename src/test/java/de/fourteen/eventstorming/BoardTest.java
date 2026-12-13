package de.fourteen.eventstorming;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * The board of every context (docs/eventstorming/&lt;context&gt;.md) is generated from its YAML
 * file; the build fails while the committed file differs.
 */
class BoardTest {

    private static final Path MODELS = Path.of("eventstorming");
    private static final Path BOARDS = Path.of("docs/eventstorming");

    @Test
    void every_context_has_its_committed_board() throws IOException {
        List<Path> models;
        try (Stream<Path> files = Files.list(MODELS)) {
            models = files.filter(p -> p.toString().endsWith(".yaml")).sorted().toList();
        }
        assertThat(models).isNotEmpty();
        for (Path model : models) {
            Model loaded = ModelLoader.load(model);
            String name = loaded.context() + ".md";
            String generated = BoardDiagram.document(loaded, model.toString());
            Path board = BOARDS.resolve(name);
            if (System.getenv("UPDATE_EVENTSTORMING_BOARD") != null) {
                Files.createDirectories(BOARDS);
                Files.writeString(board, generated);
            }
            assertThat(board)
                    .as(
                            "%s is outdated: UPDATE_EVENTSTORMING_BOARD=1 ./gradlew cleanTest test"
                                    + " --tests '*BoardTest', then commit it",
                            board)
                    .hasContent(generated);
        }
    }

    @Test
    void the_board_shows_every_edge_of_the_model() throws IOException {
        Model model = ModelLoader.load(MODELS.resolve("Notizen.yaml"));

        String diagram = BoardDiagram.diagram(model);

        assertThat(diagram).contains("flowchart LR", ":::command", ":::event", ":::decider");
        assertThat(diagram).contains("Erstellte Notizen protokollieren", "✓ notiz zaehlt einmal");
        // actors, UIs, 3 command-decider edges, emits, policy in and out, read model in and out
        assertThat(diagram.lines().filter(l -> l.contains("-->")).count()).isGreaterThan(10);
    }

    @Test
    void every_yaml_file_of_the_folder_is_valid() throws IOException {
        try (Stream<Path> files = Files.list(MODELS)) {
            files.filter(p -> p.toString().endsWith(".yaml"))
                    .forEach(p -> assertThat(ModelLoader.validate(p)).as(p.toString()).isEmpty());
        }
    }
}
