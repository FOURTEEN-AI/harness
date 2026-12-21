package de.fourteen.architecture;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaCodeUnit;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.domain.JavaModifier;
import java.lang.reflect.Parameter;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

/**
 * The names we give in compiled classes (packages, classes, fields, methods, parameters) that have
 * a word the {@link Glossary} does not know. Not looked at: synthetic members, anonymous classes,
 * the implicit methods of an enum and the methods that override one of a type outside {@code
 * de.fourteen} (a framework dictates that name). Parameter names need {@code -parameters}.
 */
final class NameViolations {

    private static final String ROOT = "de.fourteen";
    private static final String APP = "de.fourteen.notes";

    private NameViolations() {}

    static List<String> of(JavaClasses classes, Glossary glossary) {
        List<String> violations = new ArrayList<>();
        for (JavaClass type : classes) {
            if (type.getSimpleName().isEmpty() || type.getSimpleName().equals("package-info")) {
                continue;
            }
            check(
                    violations,
                    glossary,
                    type,
                    "package",
                    type.getPackageName().replaceFirst("^" + APP, ""));
            check(violations, glossary, type, "class", type.getSimpleName());
            type.getFields().stream()
                    .filter(f -> !f.getModifiers().contains(JavaModifier.SYNTHETIC))
                    .forEach(f -> check(violations, glossary, type, "field", f.getName()));
            type.getMethods().stream()
                    .filter(m -> !m.getModifiers().contains(JavaModifier.SYNTHETIC))
                    .filter(m -> !dictatedByOutside(type, m) && !isImplicitEnumMethod(type, m))
                    .forEach(m -> {
                        check(violations, glossary, type, "method", m.getName());
                        parameters(violations, glossary, type, m, m.reflect().getParameters());
                    });
            type.getConstructors()
                    .forEach(c ->
                            parameters(violations, glossary, type, c, c.reflect().getParameters()));
        }
        return violations;
    }

    private static void parameters(
            List<String> violations,
            Glossary glossary,
            JavaClass type,
            JavaCodeUnit unit,
            Parameter[] parameters) {
        Stream.of(parameters)
                .filter(p -> p.isNamePresent() && !p.isSynthetic() && !p.isImplicit())
                .forEach(p ->
                        check(
                                violations,
                                glossary,
                                type,
                                "parameter of " + unit.getName(),
                                p.getName()));
    }

    private static void check(
            List<String> violations, Glossary glossary, JavaClass type, String kind, String name) {
        List<String> unknown = glossary.unknownWords(name);
        if (!unknown.isEmpty()) {
            violations.add(
                    "%s %s of %s: unknown %s".formatted(kind, name, type.getSimpleName(), unknown));
        }
    }

    /**
     * A method of a type outside {@code de.fourteen} that this one overrides: the name is not ours.
     */
    private static boolean dictatedByOutside(JavaClass type, JavaMethod method) {
        return Stream.concat(
                        type.getAllRawSuperclasses().stream(), type.getAllRawInterfaces().stream())
                .filter(s -> !s.getPackageName().startsWith(ROOT))
                .flatMap(s -> s.getMethods().stream())
                .anyMatch(o ->
                        o.getName().equals(method.getName())
                                && o.getRawParameterTypes().equals(method.getRawParameterTypes()));
    }

    private static boolean isImplicitEnumMethod(JavaClass type, JavaMethod method) {
        return type.isEnum() && Set.of("values", "valueOf").contains(method.getName());
    }
}
