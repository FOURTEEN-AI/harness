package de.fourteen.notes.domain;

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
 * The domain model as a diagram (docs/domain-model.md), for the review: a reviewer looks at what
 * changed in the model before looking at the code. The file is generated from the classes; the
 * build fails while the committed file differs.
 */
class DomainModelTest {

    private static final Path ROOT = Path.of("src/main/java/de/fourteen/notes");
    private static final Path DOCUMENT = Path.of("docs/domain-model.md");

    @Test
    void every_class_of_the_domain_is_a_building_block_of_tactical_ddd() throws IOException {
        assertThat(modelClasses())
                .allSatisfy(type ->
                        assertThat(DomainModelDiagram.pattern(type))
                                .as(
                                        "%s needs @AggregateRoot, @Entity, @ValueObject,"
                                                + " @Repository, @Service, @Command, @DomainEvent or @SecondaryPort",
                                        type.getName())
                                .isNotNull());
    }

    @Test
    void the_committed_diagram_is_the_one_of_the_domain() throws IOException {
        String generated = DomainModelDiagram.document(modelClasses());
        if (System.getenv("UPDATE_DOMAIN_MODEL") != null) {
            Files.createDirectories(DOCUMENT.getParent());
            Files.writeString(DOCUMENT, generated);
        }
        assertThat(DOCUMENT)
                .as(
                        "docs/domain-model.md is outdated: UPDATE_DOMAIN_MODEL=1 ./gradlew cleanTest"
                                + " test --tests '*DomainModelTest', then commit it")
                .hasContent(generated);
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

    /**
     * The classes of the domain and the application that are part of the model: no annotation, no
     * exception, no Spring wiring. Found by their source files.
     */
    private static List<Class<?>> modelClasses() throws IOException {
        List<Class<?>> classes = new ArrayList<>();
        for (String ring : List.of("domain", "application")) {
            try (Stream<Path> files = Files.list(ROOT.resolve(ring))) {
                for (String name :
                        files.map(p -> p.getFileName().toString())
                                .filter(n -> n.endsWith(".java") && !n.equals("package-info.java"))
                                .map(n -> n.substring(0, n.length() - ".java".length()))
                                .toList()) {
                    Class<?> type = load(ring, name);
                    if (!type.isAnnotation() && !Throwable.class.isAssignableFrom(type)) {
                        classes.add(type);
                    }
                }
            }
        }
        assertThat(classes)
                .extracting(Class::getSimpleName)
                .contains("Note", "NoteRepository", "CreateNote");
        return classes;
    }

    private static Class<?> load(String ring, String name) {
        try {
            return Class.forName("de.fourteen.notes." + ring + "." + name);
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
