package de.fourteen.notizen;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import org.jmolecules.archunit.JMoleculesArchitectureRules;
import org.jmolecules.archunit.JMoleculesDddRules;

/**
 * The rules of jMolecules for the building blocks of tactical DDD and the rings of the onion, on
 * the production classes. {@code OnionArchitectureTest} adds the stricter rules of this project.
 */
@AnalyzeClasses(
        packagesOf = NotesApplication.class,
        importOptions = ImportOption.DoNotIncludeTests.class)
class JMoleculesRulesTest {

    @ArchTest static final ArchRule ddd = JMoleculesDddRules.all();

    @ArchTest static final ArchRule onion = JMoleculesArchitectureRules.ensureOnionSimple();

    @ArchTest static final ArchRule hexagonal = JMoleculesArchitectureRules.ensureHexagonal();
}
