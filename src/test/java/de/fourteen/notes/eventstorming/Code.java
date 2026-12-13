package de.fourteen.notes.eventstorming;

import com.tngtech.archunit.core.domain.Dependency;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.domain.JavaModifier;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import org.jmolecules.architecture.cqrs.Command;
import org.jmolecules.architecture.cqrs.CommandHandler;
import org.jmolecules.architecture.cqrs.QueryModel;
import org.jmolecules.architecture.hexagonal.SecondaryAdapter;
import org.jmolecules.architecture.hexagonal.SecondaryPort;
import org.jmolecules.ddd.annotation.AggregateRoot;
import org.jmolecules.ddd.annotation.Entity;
import org.jmolecules.ddd.annotation.Factory;
import org.jmolecules.ddd.annotation.Repository;
import org.jmolecules.ddd.annotation.Service;
import org.jmolecules.ddd.annotation.ValueObject;
import org.jmolecules.event.annotation.DomainEvent;
import org.jmolecules.event.annotation.DomainEventHandler;

/**
 * The code of one bounded context as the gate reads it: the classes of the rings under a base
 * package, found by their annotation and their name.
 */
final class Code {

    static final String APPLICATION_MODULE_LISTENER =
            "org.springframework.modulith.events.ApplicationModuleListener";
    static final String APPLICATION_EVENT_PUBLISHER =
            "org.springframework.context.ApplicationEventPublisher";

    /** The annotations of jMolecules that give a type of the domain its role. */
    private static final List<Class<? extends java.lang.annotation.Annotation>> ROLES =
            List.of(
                    AggregateRoot.class,
                    Entity.class,
                    ValueObject.class,
                    Repository.class,
                    Service.class,
                    Factory.class,
                    Command.class,
                    DomainEvent.class,
                    SecondaryPort.class);

    final String base;
    final JavaClasses main;
    final JavaClasses tests;

    Code(String base, JavaClasses main, JavaClasses tests) {
        this.base = base;
        this.main = main;
        this.tests = tests;
    }

    List<JavaClass> ring(String ring) {
        return main.stream()
                .filter(c ->
                        c.getPackageName().equals(base + "." + ring)
                                || c.getPackageName().startsWith(base + "." + ring + "."))
                .filter(c -> !c.getSimpleName().equals("package-info"))
                .filter(c -> !c.isAnonymousClass())
                .toList();
    }

    /** Domain types with a jMolecules role of this kind, by Java name. */
    Map<String, JavaClass> domainWith(Class<? extends java.lang.annotation.Annotation> role) {
        return byName(ring("domain"), c -> c.isAnnotatedWith(role));
    }

    Map<String, JavaClass> deciders() {
        return byName(
                ring("domain"),
                c -> c.isAnnotatedWith(AggregateRoot.class) || c.isAnnotatedWith(Service.class));
    }

    /** Classes of the application ring with a method that handles a domain event. */
    Map<String, JavaClass> policies() {
        return byName(ring("application"), c -> !eventHandlers(c).isEmpty());
    }

    Map<String, JavaClass> readModels() {
        return byName(ring("infrastructure"), c -> c.isAnnotatedWith(QueryModel.class));
    }

    /** Application services by the Java name of the command that their execute method takes. */
    Map<String, List<JavaClass>> applicationServices() {
        return ring("application").stream()
                .filter(c -> executedCommand(c).isPresent())
                .collect(
                        Collectors.groupingBy(
                                c -> executedCommand(c).orElseThrow().getSimpleName()));
    }

    /** The command of the public method execute(C), if the class has one. */
    Optional<JavaClass> executedCommand(JavaClass type) {
        return type.getMethods().stream()
                .filter(m -> m.getName().equals("execute"))
                .filter(m -> m.getModifiers().contains(JavaModifier.PUBLIC))
                .filter(m -> m.getRawParameterTypes().size() == 1)
                .map(m -> m.getRawParameterTypes().get(0))
                .filter(p -> p.isAnnotatedWith(Command.class))
                .findFirst();
    }

    Optional<JavaClass> port() {
        return ring("domain").stream()
                .filter(c -> c.getSimpleName().equals("DomainEvents"))
                .filter(c -> c.isAnnotatedWith(SecondaryPort.class))
                .findFirst();
    }

    boolean isAdapter(JavaClass type) {
        return type.isAnnotatedWith(SecondaryAdapter.class);
    }

    static List<JavaMethod> commandHandlers(JavaClass type) {
        return type.getMethods().stream()
                .filter(m -> m.isAnnotatedWith(CommandHandler.class))
                .toList();
    }

    static List<JavaMethod> eventHandlers(JavaClass type) {
        return type.getMethods().stream()
                .filter(m -> m.isAnnotatedWith(DomainEventHandler.class))
                .toList();
    }

    static boolean listens(JavaMethod method) {
        return method.isAnnotatedWith(APPLICATION_MODULE_LISTENER);
    }

    /** The roles of jMolecules that a type of the domain carries. */
    static List<String> roles(JavaClass type) {
        return ROLES.stream().filter(type::isAnnotatedWith).map(Class::getSimpleName).toList();
    }

    static Set<String> targetsOfCalls(JavaClass from, Predicate<JavaMethod> target) {
        return from.getMethodCallsFromSelf().stream()
                .flatMap(call -> call.getTarget().resolveMember().stream())
                .filter(target)
                .map(m -> m.getOwner().getSimpleName() + "." + m.getName())
                .collect(Collectors.toSet());
    }

    static boolean dependsOn(JavaClass from, String targetName) {
        return from.getDirectDependenciesFromSelf().stream()
                .map(Dependency::getTargetClass)
                .anyMatch(t -> t.getName().equals(targetName));
    }

    boolean isTestClassNamed(String name) {
        return tests.stream().anyMatch(c -> c.getSimpleName().equals(name));
    }

    private static Map<String, JavaClass> byName(List<JavaClass> types, Predicate<JavaClass> keep) {
        return types.stream()
                .filter(keep)
                .collect(Collectors.toMap(JavaClass::getSimpleName, c -> c, (a, b) -> a));
    }
}
