package de.fourteen.eventstorming;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.jmolecules.ddd.annotation.AggregateRoot;
import org.jmolecules.ddd.annotation.Repository;
import org.jmolecules.ddd.annotation.ValueObject;
import org.junit.jupiter.api.Test;

/**
 * The domain model of every context (docs/domain-model/&lt;context&gt;.md) as a diagram, for the
 * review: a reviewer looks at what changed in the model before looking at the code. The file is
 * generated from the classes of the context, found by its EventStorming file; the build fails while
 * the committed file differs.
 */
class DomainModelTest {

    private static final Path MODELS = Path.of("eventstorming");
    private static final Path DOCUMENTS = Path.of("docs/domain-model");
    private static final Path SOURCES = Path.of("src/main/java");

    @Test
    void every_class_of_every_context_is_a_building_block_of_tactical_ddd() throws IOException {
        for (String context : contexts()) {
            assertThat(modelClasses(context))
                    .as(context)
                    .allSatisfy(type ->
                            assertThat(DomainModelDiagram.pattern(type))
                                    .as(
                                            "%s needs @AggregateRoot, @Entity, @ValueObject,"
                                                    + " @Repository, @Service, @DomainEvent or @SecondaryPort",
                                            type.getName())
                                    .isNotNull());
        }
    }

    @Test
    void every_context_has_its_committed_diagram() throws IOException {
        for (String context : contexts()) {
            String generated = DomainModelDiagram.document(context, modelClasses(context));
            Path document = DOCUMENTS.resolve(context + ".md");
            if (System.getenv("UPDATE_DOMAIN_MODEL") != null) {
                Files.createDirectories(DOCUMENTS);
                Files.writeString(document, generated);
            }
            assertThat(document)
                    .as(
                            "%s is outdated: UPDATE_DOMAIN_MODEL=1 ./gradlew cleanTest test --tests"
                                    + " '*DomainModelTest', then commit it",
                            document)
                    .hasContent(generated);
        }
    }

    @Test
    void the_diagram_shows_building_blocks_fields_operations_and_relations() {
        assertThat(DomainModelDiagram.diagram(List.of(Order.class, Line.class, Orders.class)))
                .isEqualTo(
                        """
                        classDiagram
                            class Line {
                                <<ValueObject>>
                                String text
                            }
                            class Order {
                                <<AggregateRoot>>
                                List~Line~ lines
                                +add(Line) Order
                            }
                            class Orders {
                                <<Repository>>
                                +find() List~Order~
                            }
                            Order *-- Line
                            Order ..> Line
                            Orders ..> Order
                        """);
    }

    private static List<String> contexts() throws IOException {
        try (Stream<Path> files = Files.list(MODELS)) {
            List<String> contexts =
                    files.filter(p -> p.toString().endsWith(".yaml"))
                            .sorted()
                            .map(p -> ModelLoader.load(p).context())
                            .toList();
            assertThat(contexts).isNotEmpty();
            return contexts;
        }
    }

    /**
     * The classes of the events, the domain and the application of a context that are part of the
     * model: no annotation, no exception, no Spring wiring. Found by their source files. A context
     * need not have the ring {@code events}.
     */
    private static List<Class<?>> modelClasses(String context) throws IOException {
        String base = Gate.packageOf(context);
        List<Class<?>> classes = new ArrayList<>();
        for (String ring : List.of("events", "domain", "application")) {
            Path directory = SOURCES.resolve(base.replace('.', '/') + "/" + ring);
            if (!Files.exists(directory)) {
                continue;
            }
            try (Stream<Path> files = Files.list(directory)) {
                for (String name :
                        files.map(p -> p.getFileName().toString())
                                .filter(n -> n.endsWith(".java") && !n.equals("package-info.java"))
                                .map(n -> n.substring(0, n.length() - ".java".length()))
                                .toList()) {
                    Class<?> type = load(base + "." + ring + "." + name);
                    if (!type.isAnnotation() && !Throwable.class.isAssignableFrom(type)) {
                        classes.add(type);
                    }
                }
            }
        }
        assertThat(classes).as("classes of %s", context).isNotEmpty();
        return classes;
    }

    private static Class<?> load(String name) {
        try {
            return Class.forName(name);
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException(e);
        }
    }

    @ValueObject
    private record Line(String text) {}

    @AggregateRoot
    private record Order(List<Line> lines) {

        public Order add(Line line) {
            return this;
        }
    }

    @Repository
    private interface Orders {

        List<Order> find();
    }
}
