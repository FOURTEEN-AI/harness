package de.fourteen.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.fields;
import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import java.util.List;
import org.jmolecules.ddd.annotation.AggregateRoot;
import org.jmolecules.ddd.annotation.Entity;
import org.jmolecules.ddd.annotation.ValueObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class MutabilityTest {

    private static final ArchRule AGGREGATES_AND_ENTITIES_ARE_MUTABLE =
            classes()
                    .that()
                    .areAnnotatedWith(AggregateRoot.class)
                    .or()
                    .areAnnotatedWith(Entity.class)
                    .should(notBeRecords())
                    .andShould(haveAFieldThatCanChange())
                    .because(
                            "an aggregate or entity is its identity, not its state: a command"
                                    + " changes the object and the repository saves the changed"
                                    + " object. An immutable one would be copied for every change,"
                                    + " and two copies of one aggregate could then disagree. Make"
                                    + " it a class with fields that can change.");

    private static final ArchRule VALUE_OBJECTS_ARE_IMMUTABLE =
            fields().that()
                    .areDeclaredInClassesThat()
                    .areAnnotatedWith(ValueObject.class)
                    .and()
                    .areNotStatic()
                    .should()
                    .beFinal()
                    .because(
                            "a value object is its value, not its identity: two with the same"
                                    + " value are the same and are shared, kept in sets and used"
                                    + " as keys. A field that can change would change it for every"
                                    + " holder and break equals and hashCode. Make the field final"
                                    + " or the class a record.");

    static List<String> contexts() {
        return Contexts.names();
    }

    @ParameterizedTest
    @MethodSource("contexts")
    void aggregates_and_entities_of_the_domain_are_mutable(String context) {
        AGGREGATES_AND_ENTITIES_ARE_MUTABLE.check(domain(context));
    }

    @ParameterizedTest
    @MethodSource("contexts")
    void value_objects_of_the_domain_are_immutable(String context) {
        VALUE_OBJECTS_ARE_IMMUTABLE.check(domain(context));
    }

    @Test
    void an_aggregate_that_is_a_record_is_found() {
        assertThat(AGGREGATES_AND_ENTITIES_ARE_MUTABLE.evaluate(fixture()).getFailureReport())
                .asString()
                .contains("Immutable_aggregate is a record")
                .contains("its identity, not its state");
    }

    @Test
    void a_value_object_with_a_field_that_can_change_is_found() {
        assertThat(VALUE_OBJECTS_ARE_IMMUTABLE.evaluate(fixture()).getFailureReport())
                .asString()
                .contains("Mutable_value.value")
                .contains("its value, not its identity");
    }

    private static com.tngtech.archunit.core.domain.JavaClasses domain(String context) {
        return new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages(Contexts.packageOf(context) + ".domain");
    }

    private static com.tngtech.archunit.core.domain.JavaClasses fixture() {
        return new ClassFileImporter().importPackages("de.fourteen.fixture.mutability");
    }

    private static ArchCondition<JavaClass> notBeRecords() {
        return new ArchCondition<>("not be records") {
            @Override
            public void check(JavaClass type, ConditionEvents events) {
                events.add(
                        new SimpleConditionEvent(
                                type, !type.isRecord(), type.getName() + " is a record"));
            }
        };
    }

    private static ArchCondition<JavaClass> haveAFieldThatCanChange() {
        return new ArchCondition<>("have a field that can change") {
            @Override
            public void check(JavaClass type, ConditionEvents events) {
                boolean mutable =
                        type.getFields().stream()
                                .anyMatch(f ->
                                        !f.getModifiers().contains(JavaModifier.STATIC)
                                                && !f.getModifiers().contains(JavaModifier.FINAL));
                events.add(
                        new SimpleConditionEvent(
                                type, mutable, type.getName() + " has only final fields"));
            }
        };
    }
}
