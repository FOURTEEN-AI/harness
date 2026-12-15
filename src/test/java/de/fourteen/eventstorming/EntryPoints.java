package de.fourteen.eventstorming;

import com.tngtech.archunit.core.domain.JavaAnnotation;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.domain.JavaMethodCall;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The entry points of a context: the actor works at a UI, the UI calls an endpoint, the endpoint
 * calls the use case of a command or reads a read model. The model says this with {@code actor},
 * {@code ui} and {@code usedBy}; the gate looks for the proof in the code and in the frontend.
 *
 * <ul>
 *   <li>A command with {@code actor} or {@code ui} has an endpoint: a method of a
 *       {@code @RestController} in the ring {@code web} that calls its use case. A command with
 *       neither has none: no endpoint calls its use case.
 *   <li>A read model with {@code usedBy} has an endpoint that reads it: a GET method that calls an
 *       application service, which depends on a port of the domain that the read model implements.
 *   <li>The frontend (every {@code .ts} and {@code .tsx} file below the frontend directory, except
 *       the generated {@code api.d.ts}) names the UI as {@code data-ui="<ui>"}, and it names every
 *       endpoint as a type of the generated API description: {@code paths['/api/notes']['post']}.
 *       That is checked by the compiler, so the frontend cannot call something the API does not
 *       have.
 * </ul>
 *
 * <p>The actor has no counterpart in the code: there are no roles. It stays documentation, and the
 * gate checks only that it comes with a UI.
 */
final class EntryPoints {

    private static final String CHECK = "Entry points";
    private static final String REST_CONTROLLER =
            "org.springframework.web.bind.annotation.RestController";
    private static final String REQUEST_MAPPING =
            "org.springframework.web.bind.annotation.RequestMapping";
    private static final Map<String, String> MAPPINGS =
            Map.of(
                    "org.springframework.web.bind.annotation.GetMapping", "get",
                    "org.springframework.web.bind.annotation.PostMapping", "post",
                    "org.springframework.web.bind.annotation.PutMapping", "put",
                    "org.springframework.web.bind.annotation.DeleteMapping", "delete",
                    "org.springframework.web.bind.annotation.PatchMapping", "patch");

    /** A method of a controller that answers a request. */
    record Endpoint(JavaMethod method, String httpMethod, String path) {

        String reference() {
            return "paths['" + path + "']['" + httpMethod + "']";
        }

        @Override
        public String toString() {
            return httpMethod.toUpperCase(java.util.Locale.ROOT) + " " + path;
        }
    }

    private final Model model;
    private final Code code;
    private final Path frontend;
    private final List<Violation> violations = new ArrayList<>();

    private EntryPoints(Model model, Code code, Path frontend) {
        this.model = model;
        this.code = code;
        this.frontend = frontend;
    }

    static List<Violation> check(
            Model model,
            Code code,
            Path frontend,
            java.util.function.Function<Model.Command, JavaMethod> useCaseOf) {
        EntryPoints entryPoints = new EntryPoints(model, code, frontend);
        entryPoints.commands(useCaseOf);
        entryPoints.readModels();
        return List.copyOf(entryPoints.violations);
    }

    // ---- Commands -------------------------------------------------------------------------

    private void commands(java.util.function.Function<Model.Command, JavaMethod> useCaseOf) {
        List<Endpoint> endpoints = endpoints();
        for (Model.Command command : model.commands()) {
            String element = "command " + command.name();
            boolean hasActor = command.actor() != null;
            boolean hasUi = command.ui() != null;
            if (hasActor && !hasUi) {
                add(
                        element,
                        "-",
                        Violation.MODEL_TO_CODE,
                        "the command has an actor (" + command.actor() + ") but no ui");
            }
            JavaMethod useCase = useCaseOf.apply(command);
            if (useCase == null) {
                continue;
            }
            List<Endpoint> calling = callers(endpoints, useCase);
            if (!hasActor && !hasUi) {
                for (Endpoint endpoint : calling) {
                    add(
                            element,
                            endpoint.method().getFullName(),
                            Violation.CODE_TO_MODEL,
                            "the endpoint "
                                    + endpoint
                                    + " calls the use case, the model gives the command no actor"
                                    + " and no ui");
                }
                continue;
            }
            if (calling.isEmpty()) {
                add(
                        element,
                        useCase.getFullName(),
                        Violation.MODEL_TO_CODE,
                        "the command has an actor or a ui, so a method of a @RestController in"
                                + " the ring web calls "
                                + useCase.getFullName()
                                + ", and there is none");
            }
            if (hasUi) {
                frontendNames(element, command.ui(), calling);
            }
        }
    }

    // ---- Read models ----------------------------------------------------------------------

    private void readModels() {
        List<Endpoint> gets =
                endpoints().stream().filter(e -> e.httpMethod().equals("get")).toList();
        for (Model.ReadModel readModel : model.readModels()) {
            String element = "read model " + readModel.name();
            JavaClass type = code.readModels().get(Model.className(readModel.name()));
            if (type == null) {
                continue;
            }
            List<Endpoint> reading = readers(gets, type);
            boolean used = !readModel.usedBy().isEmpty();
            if (!used) {
                for (Endpoint endpoint : reading) {
                    add(
                            element,
                            endpoint.method().getFullName(),
                            Violation.CODE_TO_MODEL,
                            "the endpoint "
                                    + endpoint
                                    + " reads the read model, the model gives it no usedBy");
                }
                continue;
            }
            if (readModel.ui() == null) {
                add(
                        element,
                        "-",
                        Violation.MODEL_TO_CODE,
                        "the read model is used by " + readModel.usedBy() + " but has no ui");
            }
            if (reading.isEmpty()) {
                add(
                        element,
                        type.getName(),
                        Violation.MODEL_TO_CODE,
                        "the read model has usedBy, so a GET method of a @RestController in the"
                                + " ring web reads it: it calls an application service that"
                                + " depends on a port of the domain that "
                                + type.getSimpleName()
                                + " implements, and there is none");
            }
            if (readModel.ui() != null) {
                frontendNames(element, readModel.ui(), reading);
            }
        }
    }

    /** GET methods whose call reaches the read model through a port of the domain. */
    private List<Endpoint> readers(List<Endpoint> gets, JavaClass readModel) {
        Set<String> ports =
                readModel.getAllRawInterfaces().stream()
                        .filter(i -> i.getPackageName().equals(code.base + ".domain"))
                        .map(JavaClass::getName)
                        .collect(Collectors.toSet());
        Set<String> services =
                code.ring("application").stream()
                        .filter(c ->
                                c.getDirectDependenciesFromSelf().stream()
                                        .anyMatch(
                                                d -> ports.contains(d.getTargetClass().getName())))
                        .map(JavaClass::getName)
                        .collect(Collectors.toSet());
        return gets.stream()
                .filter(e ->
                        e.method().getMethodCallsFromSelf().stream()
                                .anyMatch(
                                        call -> services.contains(call.getTargetOwner().getName())))
                .toList();
    }

    // ---- Frontend -------------------------------------------------------------------------

    private void frontendNames(String element, String ui, List<Endpoint> endpoints) {
        String source = frontendSource();
        String marker = "data-ui=\"" + ui + "\"";
        if (!source.contains(marker) && !source.contains("data-ui='" + ui + "'")) {
            add(
                    element,
                    "-",
                    Violation.MODEL_TO_CODE,
                    "the frontend (" + frontend + ") has no element with " + marker);
        }
        for (Endpoint endpoint : endpoints) {
            String reference = endpoint.reference();
            if (!source.contains(reference) && !source.contains(reference.replace('\'', '"'))) {
                add(
                        element,
                        endpoint.method().getFullName(),
                        Violation.MODEL_TO_CODE,
                        "the frontend ("
                                + frontend
                                + ") does not use the endpoint "
                                + endpoint
                                + ": it names the type "
                                + reference
                                + " of the generated API description");
            }
        }
    }

    private String frontendSource() {
        if (!Files.isDirectory(frontend)) {
            return "";
        }
        try (Stream<Path> files = Files.walk(frontend)) {
            return files.filter(Files::isRegularFile)
                    .filter(f -> f.toString().endsWith(".ts") || f.toString().endsWith(".tsx"))
                    .filter(f -> !f.getFileName().toString().equals("api.d.ts"))
                    .sorted()
                    .map(EntryPoints::read)
                    .collect(Collectors.joining("\n"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // ---- Endpoints of the controllers -------------------------------------------------------

    private List<Endpoint> endpoints() {
        List<Endpoint> found = new ArrayList<>();
        for (JavaClass controller : code.ring("web")) {
            if (!controller.isAnnotatedWith(REST_CONTROLLER)) {
                continue;
            }
            String prefix =
                    controller
                            .tryGetAnnotationOfType(REQUEST_MAPPING)
                            .map(a -> pathOf(a))
                            .orElse("");
            for (JavaMethod method : controller.getMethods()) {
                for (JavaAnnotation<JavaMethod> annotation : method.getAnnotations()) {
                    String httpMethod = MAPPINGS.get(annotation.getRawType().getName());
                    if (httpMethod != null) {
                        found.add(
                                new Endpoint(method, httpMethod, join(prefix, pathOf(annotation))));
                    }
                }
            }
        }
        return found;
    }

    private static List<Endpoint> callers(List<Endpoint> endpoints, JavaMethod useCase) {
        return endpoints.stream()
                .filter(e ->
                        e.method().getMethodCallsFromSelf().stream()
                                .map(JavaMethodCall::getTarget)
                                .anyMatch(t ->
                                        t.getOwner().equals(useCase.getOwner())
                                                && t.getName().equals(useCase.getName())))
                .toList();
    }

    /** The first path of a mapping annotation, from {@code value} or {@code path}. */
    private static String pathOf(JavaAnnotation<?> annotation) {
        Set<String> paths = new LinkedHashSet<>();
        for (String property : List.of("value", "path")) {
            annotation
                    .get(property)
                    .filter(Object[].class::isInstance)
                    .map(Object[].class::cast)
                    .ifPresent(values -> {
                        for (Object value : values) {
                            paths.add(String.valueOf(value));
                        }
                    });
        }
        return paths.stream().findFirst().orElse("");
    }

    private static String join(String prefix, String path) {
        String joined = (prefix + "/" + path).replaceAll("/+", "/");
        return joined.length() > 1 && joined.endsWith("/")
                ? joined.substring(0, joined.length() - 1)
                : joined;
    }

    private void add(String modelElement, String codeElement, String direction, String text) {
        violations.add(new Violation(CHECK, modelElement, codeElement, direction, text));
    }
}
