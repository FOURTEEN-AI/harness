package de.fourteen.eventstorming;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The Markdown files of the repository and the code in them: fenced blocks and inline code. */
final class MarkdownDocs {

    private static final Set<String> SKIPPED_DIRECTORIES =
            Set.of(".git", ".gradle", "build", "node_modules");
    private static final Pattern FENCE =
            Pattern.compile("^```(\\w*)\\n(.*?)^```$", Pattern.DOTALL | Pattern.MULTILINE);
    private static final Pattern INLINE_CODE = Pattern.compile("`([^`\\n]+)`");

    private MarkdownDocs() {}

    /** Every Markdown file below the working directory, except build output and dependencies. */
    static List<Path> files() throws IOException {
        Collector collector = new Collector();
        Files.walkFileTree(Path.of("."), collector);
        assertThat(collector.files).as("Markdown files").isNotEmpty();
        return collector.files;
    }

    /** The content of the fenced blocks whose language is one of the given ones. */
    static List<String> fencedBlocks(String markdown, Set<String> languages) {
        List<String> blocks = new ArrayList<>();
        Matcher fence = FENCE.matcher(markdown);
        while (fence.find()) {
            if (languages.contains(fence.group(1))) {
                blocks.add(fence.group(2));
            }
        }
        return blocks;
    }

    /** The code spans outside of fenced blocks. */
    static List<String> inlineCode(String markdown) {
        List<String> spans = new ArrayList<>();
        Matcher inline = INLINE_CODE.matcher(FENCE.matcher(markdown).replaceAll(""));
        while (inline.find()) {
            spans.add(inline.group(1));
        }
        return spans;
    }

    private static final class Collector extends SimpleFileVisitor<Path> {

        private final List<Path> files = new ArrayList<>();

        @Override
        public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
            Path name = dir.getFileName();
            return name != null && SKIPPED_DIRECTORIES.contains(name.toString())
                    ? FileVisitResult.SKIP_SUBTREE
                    : FileVisitResult.CONTINUE;
        }

        @Override
        public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
            if (file.toString().endsWith(".md")) {
                files.add(file);
            }
            return FileVisitResult.CONTINUE;
        }
    }
}
