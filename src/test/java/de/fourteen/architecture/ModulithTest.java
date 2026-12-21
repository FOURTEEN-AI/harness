package de.fourteen.architecture;

import de.fourteen.notes.Application;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

/**
 * The modules of Spring Modulith are the bounded contexts, the packages directly below {@code
 * de.fourteen.notes}. A module is reachable by another only through its named interface {@code
 * events}: the rest of it is internal, and the modules have no cycle.
 */
class ModulithTest {

    @Test
    void the_contexts_are_modules_that_touch_only_the_events_of_each_other() {
        ApplicationModules.of(Application.class).verify();
    }
}
