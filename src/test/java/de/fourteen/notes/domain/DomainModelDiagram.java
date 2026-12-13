package de.fourteen.notes.domain;

import java.lang.annotation.Annotation;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.jmolecules.architecture.cqrs.Command;
import org.jmolecules.architecture.hexagonal.SecondaryPort;
import org.jmolecules.architecture.onion.simplified.ApplicationRing;
import org.jmolecules.ddd.annotation.AggregateRoot;
import org.jmolecules.ddd.annotation.Entity;
import org.jmolecules.ddd.annotation.Repository;
import org.jmolecules.ddd.annotation.Service;
import org.jmolecules.ddd.annotation.ValueObject;
import org.jmolecules.event.annotation.DomainEvent;
import org.jspecify.annotations.Nullable;

/**
 * Draws the domain as a Mermaid class diagram, from the compiled classes and their {@link Tactical}
 * building block: fields, the operations of a class, and which class holds or uses which.
 */
final class DomainModelDiagram {

    private DomainModelDiagram() {}

    /** The Markdown document that is committed as docs/domain-model.md. */
    static String document(List<Class<?>> types) {
        return """
        # Domain model

        Generated from the classes of `de.fourteen.notes.domain` by `DomainModelTest`; do not edit.
        The pre-commit hook regenerates it. By hand: `UPDATE_DOMAIN_MODEL=1 ./gradlew cleanTest test --tests '*DomainModelTest'`,
        then commit this file. `./gradlew build` fails while it differs.

        A solid diamond is a field (the whole holds the part), a dashed arrow is a use in the
        signature of an operation. The building block is the `<<stereotype>>`.

        ```mermaid
        %s```
        """
                .formatted(diagram(types));
    }

    static String diagram(List<Class<?>> types) {
        List<Class<?>> sorted =
                types.stream().sorted(Comparator.comparing(Class::getSimpleName)).toList();
        StringBuilder out = new StringBuilder("classDiagram\n");
        for (Class<?> type : sorted) {
            out.append("    class ").append(type.getSimpleName()).append(" {\n");
            out.append("        <<").append(pattern(type)).append(">>\n");
            for (String line : members(type)) {
                out.append("        ").append(line).append('\n');
            }
            out.append("    }\n");
        }
        for (String relation : relations(sorted)) {
            out.append("    ").append(relation).append('\n');
        }
        return out.toString();
    }

    /**
     * The building block, or null for a class that is none; the model test rejects such a class.
     */
    static @Nullable String pattern(Class<?> type) {
        if (type.isAnnotationPresent(AggregateRoot.class)) {
            return "AggregateRoot";
        }
        if (type.isAnnotationPresent(Entity.class)) {
            return "Entity";
        }
        if (type.isAnnotationPresent(ValueObject.class)) {
            return "ValueObject";
        }
        if (type.isAnnotationPresent(Repository.class)) {
            return "Repository";
        }
        if (type.isAnnotationPresent(Service.class)) {
            return "DomainService";
        }
        if (type.isAnnotationPresent(Command.class)) {
            return "Command";
        }
        if (type.isAnnotationPresent(DomainEvent.class)) {
            return "DomainEvent";
        }
        if (type.isAnnotationPresent(SecondaryPort.class)) {
            return "Port";
        }
        if (isUseCase(type)) {
            return "UseCases";
        }
        return null;
    }

    private static boolean isUseCase(Class<?> type) {
        Annotation ring = type.getPackage().getAnnotation(ApplicationRing.class);
        return ring != null;
    }

    private static List<String> members(Class<?> type) {
        List<String> lines = new ArrayList<>();
        for (Field field : isUseCase(type) ? List.<Field>of() : fields(type)) {
            lines.add(typeName(field.getGenericType()) + " " + field.getName());
        }
        for (Method method : operations(type)) {
            String parameters =
                    Arrays.stream(method.getGenericParameterTypes())
                            .map(DomainModelDiagram::typeName)
                            .collect(Collectors.joining(", "));
            lines.add(
                    "+"
                            + method.getName()
                            + "("
                            + parameters
                            + ")"
                            + (Modifier.isStatic(method.getModifiers()) ? "$" : "")
                            + " "
                            + typeName(method.getGenericReturnType()));
        }
        return lines;
    }

    private static List<Field> fields(Class<?> type) {
        return Arrays.stream(type.getDeclaredFields())
                .filter(f -> !Modifier.isStatic(f.getModifiers()) && !f.isSynthetic())
                .toList();
    }

    /**
     * The public operations that the class declares: no accessor of a record, nothing of Object.
     */
    private static List<Method> operations(Class<?> type) {
        Set<String> accessors =
                type.isRecord()
                        ? Arrays.stream(type.getRecordComponents())
                                .map(RecordComponent::getName)
                                .collect(Collectors.toSet())
                        : Set.of();
        return Arrays.stream(type.getDeclaredMethods())
                .filter(m -> Modifier.isPublic(m.getModifiers()) && !m.isSynthetic())
                .filter(m -> !(accessors.contains(m.getName()) && m.getParameterCount() == 0))
                .filter(m -> !Set.of("toString", "hashCode", "equals").contains(m.getName()))
                .sorted(Comparator.comparing(Method::getName))
                .toList();
    }

    private static Set<String> relations(List<Class<?>> types) {
        Set<Class<?>> known = new LinkedHashSet<>(types);
        Set<String> relations = new TreeSet<>();
        for (Class<?> type : types) {
            String from = type.getSimpleName();
            for (Field field : fields(type)) {
                for (Class<?> target : mentioned(field.getGenericType(), known)) {
                    relations.add(
                            from + (isUseCase(type) ? " --> " : " *-- ") + target.getSimpleName());
                }
            }
            for (Method method : operations(type)) {
                List<Type> signature = new ArrayList<>(List.of(method.getGenericParameterTypes()));
                signature.add(method.getGenericReturnType());
                for (Type part : signature) {
                    for (Class<?> target : mentioned(part, known)) {
                        if (target == type) {
                            continue;
                        }
                        relations.add(from + " ..> " + target.getSimpleName());
                    }
                }
            }
        }
        return relations;
    }

    /** The classes of the domain that a type is or names as a type argument. */
    private static List<Class<?>> mentioned(Type type, Set<Class<?>> known) {
        List<Class<?>> found = new ArrayList<>();
        if (type instanceof Class<?> c && known.contains(c)) {
            found.add(c);
        } else if (type instanceof ParameterizedType p) {
            for (Type argument : p.getActualTypeArguments()) {
                found.addAll(mentioned(argument, known));
            }
        }
        return found;
    }

    /** Simple names, and {@code ~} for generics, which Mermaid wants instead of angle brackets. */
    private static String typeName(Type type) {
        return type.getTypeName()
                .replaceAll("[\\w.]*\\$", "")
                .replaceAll("[\\w$]+\\.", "")
                .replace('<', '~')
                .replace('>', '~');
    }
}
