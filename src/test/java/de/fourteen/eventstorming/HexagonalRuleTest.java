package de.fourteen.eventstorming;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.importer.ClassFileImporter;
import org.jmolecules.archunit.JMoleculesArchitectureRules;
import org.junit.jupiter.api.Test;

/**
 * Does the Hexagonal rule of jMolecules bite? A primary adapter that holds a secondary adapter is
 * what the rule exists for; the production code has none, so the rule there is green for a reason.
 */
class HexagonalRuleTest {

    @Test
    void a_primary_adapter_that_uses_a_secondary_adapter_is_found() {
        var classes =
                new ClassFileImporter()
                        .importPackages(
                                "de.fourteen.hexagon",
                                "de.fourteen.fixture.leistungsantrag.infrastructure");

        var result = JMoleculesArchitectureRules.ensureHexagonal().evaluate(classes);

        assertThat(result.hasViolation()).isTrue();
    }
}
