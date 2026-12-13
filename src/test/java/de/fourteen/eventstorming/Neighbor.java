package de.fourteen.eventstorming;

import com.tngtech.archunit.core.domain.JavaClasses;
import java.nio.file.Path;

/**
 * Another bounded context, as far as the gate needs it to check the {@code imports} of a context:
 * its model file, its base package and its production classes. The gate does not check the neighbor
 * itself; its own gate does that.
 */
public record Neighbor(Path modelFile, String base, JavaClasses main) {}
