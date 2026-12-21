package de.fourteen.eventstorming;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.domain.JavaMethodCall;
import java.lang.reflect.RecordComponent;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.jmolecules.architecture.cqrs.Command;
import org.jmolecules.architecture.cqrs.CommandHandler;
import org.jmolecules.ddd.annotation.AggregateRoot;
import org.jmolecules.ddd.annotation.Service;
import org.jmolecules.ddd.annotation.ValueObject;
import org.jmolecules.event.annotation.DomainEvent;
import org.jspecify.annotations.Nullable;

/**
 * The gate: builds the graph of the model and the graph of the code and compares them in both
 * directions. Every finding is a {@link Violation}; the build fails while there is one.
 *
 * <p>The code is read with ArchUnit from the compiled classes of the production code. An edge of
 * the model counts as proven when a signature or a call in the code says it.
 */
public final class Gate {

    private static final String ELEMENTS = "Elements";
    private static final String ROLE = "Role";

    private final Path modelFile;
    private final Model model;
    private final Code code;
    private final List<Neighbor> neighbors;
    private final String root;
    private final Path frontend;
    private final List<Violation> violations = new ArrayList<>();

    private Gate(
            Path modelFile,
            Model model,
            Code code,
            List<Neighbor> neighbors,
            String root,
            Path frontend) {
        this.modelFile = modelFile;
        this.model = model;
        this.code = code;
        this.neighbors = neighbors;
        this.root = root;
        this.frontend = frontend;
    }

    /**
     * All findings for one context.
     *
     * @param modelFile the YAML file of the context
     * @param base the base package of the context; its rings are {@code base.domain} and so on
     * @param main the production classes
     * @param tests the test classes, where the tests of the invariants are looked up
     */
    public static List<Violation> check(
            Path modelFile, String base, JavaClasses main, JavaClasses tests) {
        return check(modelFile, base, main, tests, List.of());
    }

    /**
     * All findings for one context that listens to events of other contexts.
     *
     * @param neighbors the contexts named in {@code imports} of the model
     */
    public static List<Violation> check(
            Path modelFile,
            String base,
            JavaClasses main,
            JavaClasses tests,
            List<Neighbor> neighbors) {
        return check(modelFile, ROOT, base, main, tests, neighbors);
    }

    /** The sources of the frontend of the product: the proof of {@code ui} and {@code usedBy}. */
    public static final Path FRONTEND = Path.of("frontend/src");

    /**
     * All findings for a context whose package is not directly below {@code de.fourteen.notes}: the
     * fixtures of the gate tests live below {@code de.fourteen.fixture}, so that they do not look
     * like contexts of the product.
     *
     * @param root the package below which the package of the context is its name in lower case
     */
    public static List<Violation> check(
            Path modelFile,
            String root,
            String base,
            JavaClasses main,
            JavaClasses tests,
            List<Neighbor> neighbors) {
        return check(modelFile, root, base, main, tests, neighbors, FRONTEND);
    }

    /**
     * All findings for a context, with the sources of the frontend where the gate looks for the UI
     * of the context.
     *
     * @param frontend the directory with the {@code .ts} and {@code .tsx} files of the frontend
     */
    public static List<Violation> check(
            Path modelFile,
            String root,
            String base,
            JavaClasses main,
            JavaClasses tests,
            List<Neighbor> neighbors,
            Path frontend) {
        List<Violation> schema = ModelLoader.validate(modelFile);
        if (!schema.isEmpty()) {
            return schema;
        }
        Model model = ModelLoader.load(modelFile);
        List<Violation> references = ModelReferences.check(model);
        if (!references.isEmpty()) {
            return references;
        }
        Gate gate =
                new Gate(modelFile, model, new Code(base, main, tests), neighbors, root, frontend);
        gate.run();
        return List.copyOf(gate.violations);
    }

    private void run() {
        contextFile();
        contextPackage();
        elements();
        roles();
        valueTypes();
        eventsKnowNoOtherRing();
        imports();
        payloads();
        commandToDecider();
        commandToApplicationService();
        deciderToEvent();
        port();
        eventToPolicyToCommand();
        eventToReadModel();
        listeners();
        invariants();
        dependencies();
        entryPoints();
    }

    private void entryPoints() {
        Map<String, List<JavaMethod>> useCases = code.useCases();
        violations.addAll(
                EntryPoints.check(
                        model,
                        code,
                        frontend,
                        command -> {
                            List<JavaMethod> found =
                                    useCases.getOrDefault(
                                            Model.methodName(command.name()), List.of());
                            return found.size() == 1 ? found.get(0) : null;
                        }));
    }

    // ---- Package of the context -----------------------------------------------------------

    /** The file of a context is named after the context: Notizen.yaml for the context Notizen. */
    private void contextFile() {
        String wanted = model.context() + ".yaml";
        String actual = String.valueOf(modelFile.getFileName());
        if (!actual.equals(wanted)) {
            add(
                    "File",
                    "context " + model.context(),
                    modelFile.toString(),
                    Violation.MODEL_TO_CODE,
                    "the file of a context is named after it, " + wanted + ", not " + actual);
        }
    }

    /** The package of every context under the root of the project. */
    static final String ROOT = "de.fourteen.notes";

    /** The package of a context: the root, then the name of the context in lower case. */
    public static String packageOf(String context) {
        return packageOf(ROOT, context);
    }

    private static String packageOf(String root, String context) {
        return root + "." + context.replace(" ", "").toLowerCase(java.util.Locale.ROOT);
    }

    /**
     * Below the root ({@code de.fourteen.notes}) the code is split by context: the next package is
     * the name of the context in lower case, {@code notizen} for Notizen. Its rings are below it.
     */
    private void contextPackage() {
        String wanted = packageOf(root, model.context());
        if (!code.base.equals(wanted)) {
            add(
                    "Package",
                    "context " + model.context(),
                    code.base,
                    Violation.MODEL_TO_CODE,
                    "the code of a context is in the package "
                            + wanted
                            + " (the root "
                            + root
                            + ", then the name of the context in lower case), not in "
                            + code.base);
        }
    }

    // ---- Elements and roles -------------------------------------------------------------

    private void elements() {
        compare(
                "decider",
                names(model.deciders(), Model.Decider::name),
                Model::className,
                locations(code.deciders()),
                "a class with @AggregateRoot or @Service in the domain ring");
        for (Model.Decider decider : model.deciders()) {
            JavaClass type = code.deciders().get(Model.className(decider.name()));
            if (type != null) {
                boolean aggregate = type.isAnnotatedWith(AggregateRoot.class);
                if (aggregate != (decider.kind() == Model.Decider.Kind.aggregate)) {
                    add(
                            ELEMENTS,
                            decider.name(),
                            type.getName(),
                            Violation.MODEL_TO_CODE,
                            "the model says "
                                    + decider.kind()
                                    + ", the class is "
                                    + (aggregate ? "an @AggregateRoot" : "a @Service"));
                }
            }
        }
        Map<String, String> useCases = new java.util.TreeMap<>();
        code.useCases()
                .forEach((name, methods) -> useCases.put(name, methods.get(0).getFullName()));
        compare(
                "command",
                names(model.commands(), Model.Command::name),
                Model::methodName,
                useCases,
                "a public @CommandHandler method in the application ring");
        compare(
                "event",
                names(model.events(), Model.Event::name),
                Model::className,
                locations(code.events()),
                "a record with @DomainEvent in the events ring");
        compare(
                "policy",
                names(model.policies(), Model.Policy::name),
                Model::className,
                locations(code.policies()),
                "a class of the application ring with a @DomainEventHandler method");
        compare(
                "read model",
                names(model.readModels(), Model.ReadModel::name),
                Model::className,
                locations(code.readModels()),
                "a class with @QueryModel in the infrastructure ring");
    }

    private static Map<String, String> locations(Map<String, JavaClass> types) {
        Map<String, String> locations = new java.util.TreeMap<>();
        types.forEach((name, type) -> locations.put(name, type.getName()));
        return locations;
    }

    private void compare(
            String kind,
            Set<String> modelNames,
            java.util.function.Function<String, String> javaName,
            Map<String, String> codeElements,
            String wanted) {
        for (String name : modelNames) {
            if (!codeElements.containsKey(javaName.apply(name))) {
                add(
                        ELEMENTS,
                        kind + " " + name,
                        "-",
                        Violation.MODEL_TO_CODE,
                        "the code has no " + wanted + " named " + javaName.apply(name));
            }
        }
        Set<String> expected = modelNames.stream().map(javaName).collect(Collectors.toSet());
        codeElements.forEach((name, location) -> {
            if (!expected.contains(name)) {
                add(
                        ELEMENTS,
                        "-",
                        location,
                        Violation.CODE_TO_MODEL,
                        "the model has no "
                                + kind
                                + " '"
                                + name.replace('_', ' ')
                                + "': add it to the model or remove it from the code");
            }
        });
    }

    /** Every type of the domain has exactly one role of jMolecules; exceptions need none. */
    private void roles() {
        for (JavaClass type : code.ring("domain")) {
            if (type.isAssignableTo(Throwable.class)
                    || type.isAnnotation()
                    || insideException(type)
                    || insideDecider(type)) {
                continue;
            }
            if (type.isAnnotatedWith(Command.class)) {
                add(
                        ROLE,
                        "-",
                        type.getName(),
                        Violation.CODE,
                        "a command is the @CommandHandler method of an application service, not a"
                                + " type: remove @Command from "
                                + type.getSimpleName());
                continue;
            }
            if (type.isAnnotatedWith(DomainEvent.class)) {
                add(
                        "Events",
                        "-",
                        type.getName(),
                        Violation.CODE,
                        "an event belongs in the ring events, not in the domain: move "
                                + type.getSimpleName());
                continue;
            }
            List<String> roles = Code.roles(type);
            if (roles.size() != 1) {
                add(
                        ROLE,
                        "-",
                        type.getName(),
                        Violation.CODE,
                        roles.isEmpty()
                                ? "a type of the domain needs a role of jMolecules (@AggregateRoot,"
                                        + " @ValueObject, @Repository or @Service)"
                                : "a type of the domain has exactly one role, this one has "
                                        + roles);
            }
        }
    }

    /** A record nested in a decider is the result of its handler: it belongs to the decider. */
    private static boolean insideDecider(JavaClass type) {
        return type.getEnclosingClass()
                .map(outer ->
                        outer.isAnnotatedWith(AggregateRoot.class)
                                || outer.isAnnotatedWith(Service.class))
                .orElse(false);
    }

    /** A type nested in an exception, such as its kind, belongs to the exception. */
    private static boolean insideException(JavaClass type) {
        return type.getEnclosingClass()
                .map(outer -> outer.isAssignableTo(Throwable.class) || insideException(outer))
                .orElse(false);
    }

    /** The types of an event payload that need no class of the context. */
    private static final Set<String> SCALARS =
            Set.of(
                    "String",
                    "boolean",
                    "byte",
                    "short",
                    "int",
                    "long",
                    "float",
                    "double",
                    "char",
                    "Boolean",
                    "Byte",
                    "Short",
                    "Integer",
                    "Long",
                    "Float",
                    "Double",
                    "Character",
                    "Instant");

    /**
     * The payload of a command is made of business types: classes with {@code @ValueObject} in the
     * domain. The payload of an event is the published language of the context: primitive types,
     * {@code String}, {@code Instant} or types of the ring {@code events}, never a type of the
     * domain.
     */
    private void valueTypes() {
        Map<String, JavaClass> valueObjects = code.domainWith(ValueObject.class);
        Set<String> eventTypes =
                code.ring("events").stream()
                        .map(JavaClass::getSimpleName)
                        .collect(Collectors.toSet());
        Set<String> commandTypes = new TreeSet<>();
        model.commands().forEach(c -> c.payload().forEach(f -> commandTypes.add(f.type())));
        for (String type : commandTypes) {
            requireValueObject(valueObjects, type);
        }
        for (Model.Event event : model.events()) {
            for (Model.Field field : event.payload()) {
                String type = Model.className(field.type());
                if (!SCALARS.contains(type) && !eventTypes.contains(type)) {
                    add(
                            "Business type",
                            event.name() + "." + field.name(),
                            "-",
                            Violation.MODEL_TO_CODE,
                            "the payload of an event is a primitive type, String, Instant or a"
                                    + " type of the ring events, not "
                                    + field.type());
                }
            }
        }
    }

    private void requireValueObject(Map<String, JavaClass> valueObjects, String type) {
        if (!valueObjects.containsKey(Model.className(type))) {
            add(
                    "Business type",
                    type,
                    "-",
                    Violation.MODEL_TO_CODE,
                    "a payload type is a class with @ValueObject in the domain ring named "
                            + Model.className(type));
        }
    }

    /**
     * The ring {@code events} is what other contexts see, so it knows no other ring of this
     * context: a type of the domain in an event would pull the domain into every listener.
     */
    private void eventsKnowNoOtherRing() {
        for (JavaClass type : code.ring("events")) {
            for (var dependency : type.getDirectDependenciesFromSelf()) {
                JavaClass target = dependency.getTargetClass();
                String ring = ringOf(target);
                if (target.getPackageName().startsWith(code.base + ".")
                        && !ring.isEmpty()
                        && !ring.equals("events")) {
                    add(
                            "Events",
                            "-",
                            type.getName(),
                            Violation.CODE,
                            "the events ring knows no other ring of the context, but "
                                    + type.getSimpleName()
                                    + " uses "
                                    + target.getName()
                                    + " ("
                                    + ring
                                    + ")");
                }
            }
        }
    }

    // ---- Imports ---------------------------------------------------------------------------

    /**
     * An imported event is the event of another context, not a copy: the model of that context has
     * it with the same payload, its record exists there, and the policy or read model takes that
     * record.
     */
    private void imports() {
        Set<String> listeners = new HashSet<>();
        listenersOf(code.policies().values(), listeners);
        listenersOf(code.readModels().values(), listeners);
        for (Model.Import imported : model.imports()) {
            String element = "import " + imported.event() + " from " + imported.context();
            Neighbor neighbor = neighborOf(imported.context());
            if (neighbor == null) {
                add(
                        "Imports",
                        element,
                        "-",
                        Violation.MODEL_TO_CODE,
                        "the gate has no model of the context "
                                + imported.context()
                                + ": pass it as a neighbor");
                continue;
            }
            Model theirs = ModelLoader.load(neighbor.modelFile());
            Model.Event event = theirs.event(imported.event()).orElse(null);
            if (event == null) {
                add(
                        "Imports",
                        element,
                        neighbor.modelFile().toString(),
                        Violation.MODEL_TO_CODE,
                        "the model of "
                                + imported.context()
                                + " has no event '"
                                + imported.event()
                                + "'");
            } else {
                samePayload(element, imported.payload(), event.payload(), neighbor);
            }
            String className = Model.className(imported.event());
            JavaClass record = domainEvent(neighbor, className);
            if (record == null) {
                add(
                        "Imports",
                        element,
                        neighbor.base() + ".events." + className,
                        Violation.MODEL_TO_CODE,
                        "the code of "
                                + imported.context()
                                + " has no record "
                                + className
                                + " with @DomainEvent in its events ring");
            }
            boolean used =
                    model.policies().stream().anyMatch(p -> p.on().equals(imported.event()))
                            || model.readModels().stream()
                                    .anyMatch(r -> r.from().contains(imported.event()));
            if (!used) {
                add(
                        "Imports",
                        element,
                        "-",
                        Violation.MODEL,
                        "no policy or read model of this context listens to the event: remove the"
                                + " import");
            }
            for (String listened : listeners) {
                boolean same = listened.endsWith("." + className);
                if (same && (record == null || !listened.equals(record.getName()))) {
                    add(
                            "Imports",
                            element,
                            listened,
                            Violation.CODE_TO_MODEL,
                            "a handler takes "
                                    + listened
                                    + ", not the record of "
                                    + imported.context()
                                    + (record == null ? "" : " (" + record.getName() + ")")
                                    + ": an event of another context is imported, not copied");
                }
            }
            if (code.events().containsKey(className)) {
                add(
                        "Imports",
                        element,
                        code.events().get(className).getName(),
                        Violation.CODE,
                        "the events ring has its own copy of the event; remove it and import "
                                + (record == null ? className : record.getName()));
            }
        }
    }

    private void listenersOf(java.util.Collection<JavaClass> types, Set<String> events) {
        for (JavaClass type : types) {
            for (JavaMethod handler : Code.eventHandlers(type)) {
                handler.getRawParameterTypes().forEach(p -> events.add(p.getName()));
            }
        }
    }

    private @Nullable Neighbor neighborOf(String context) {
        return neighbors.stream()
                .filter(n -> ModelLoader.load(n.modelFile()).context().equals(context))
                .findFirst()
                .orElse(null);
    }

    private static @Nullable JavaClass domainEvent(Neighbor neighbor, String className) {
        return neighbor.main().stream()
                .filter(c -> c.getPackageName().equals(neighbor.base() + ".events"))
                .filter(c -> c.getSimpleName().equals(className))
                .filter(c -> c.isAnnotatedWith(DomainEvent.class))
                .findFirst()
                .orElse(null);
    }

    private void samePayload(
            String element, List<Model.Field> ours, List<Model.Field> theirs, Neighbor neighbor) {
        Map<String, Model.Field> byName = new java.util.LinkedHashMap<>();
        theirs.forEach(f -> byName.put(f.name(), f));
        for (Model.Field field : ours) {
            Model.Field other = byName.remove(field.name());
            if (other == null) {
                add(
                        "Imports",
                        element + "." + field.name(),
                        neighbor.modelFile().toString(),
                        Violation.MODEL_TO_CODE,
                        "the event has no payload field '" + field.name() + "' in its own context");
            } else if (!other.type().equals(field.type()) || other.optional() != field.optional()) {
                add(
                        "Imports",
                        element + "." + field.name(),
                        neighbor.modelFile() + " " + field.name(),
                        Violation.MODEL_TO_CODE,
                        "this model says "
                                + describe(field)
                                + ", the context of the event says "
                                + describe(other));
            }
        }
        for (String extra : byName.keySet()) {
            add(
                    "Imports",
                    "-",
                    neighbor.modelFile() + " " + extra,
                    Violation.CODE_TO_MODEL,
                    "the event has a payload field '"
                            + extra
                            + "' that the import of "
                            + element
                            + " does not list");
        }
    }

    private static String describe(Model.Field field) {
        return field.type() + (field.optional() ? " (optional)" : "");
    }

    // ---- Payload ---------------------------------------------------------------------------

    private void payloads() {
        Map<String, JavaClass> events = code.events();
        Map<String, List<JavaMethod>> useCases = code.useCases();
        for (Model.Command command : model.commands()) {
            List<JavaMethod> methods =
                    useCases.getOrDefault(Model.methodName(command.name()), List.of());
            if (!methods.isEmpty()) {
                parameters("command " + command.name(), command.payload(), methods.get(0));
            }
        }
        for (Model.Event event : model.events()) {
            payload(
                    "event " + event.name(),
                    event.payload(),
                    events.get(Model.className(event.name())));
        }
    }

    private void parameters(String element, List<Model.Field> fields, JavaMethod method) {
        java.lang.reflect.Parameter[] parameters = method.reflect().getParameters();
        Map<String, java.lang.reflect.Parameter> byName = new java.util.LinkedHashMap<>();
        for (java.lang.reflect.Parameter parameter : parameters) {
            if (!parameter.isNamePresent()) {
                add(
                        "Payload",
                        element,
                        method.getFullName(),
                        Violation.CODE,
                        "the names of the parameters are not in the class file: compile with -parameters");
                return;
            }
            byName.put(parameter.getName(), parameter);
        }
        for (Model.Field field : fields) {
            java.lang.reflect.Parameter parameter = byName.remove(field.name());
            if (parameter == null) {
                add(
                        "Payload",
                        element + "." + field.name(),
                        method.getFullName(),
                        Violation.MODEL_TO_CODE,
                        "the method has no parameter '" + field.name() + "'");
                continue;
            }
            String actual = parameter.getType().getSimpleName();
            if (!actual.equals(Model.className(field.type()))) {
                add(
                        "Payload",
                        element + "." + field.name(),
                        method.getFullName() + "." + field.name(),
                        Violation.MODEL_TO_CODE,
                        "the model says " + field.type() + ", the code has " + actual);
            }
            boolean nullable = parameter.getAnnotatedType().isAnnotationPresent(Nullable.class);
            if (nullable != field.optional()) {
                add(
                        "Payload",
                        element + "." + field.name(),
                        method.getFullName() + "." + field.name(),
                        Violation.MODEL_TO_CODE,
                        field.optional()
                                ? "the model says optional, the parameter is not @Nullable"
                                : "the parameter is @Nullable, the model does not say optional");
            }
        }
        for (String extra : byName.keySet()) {
            add(
                    "Payload",
                    "-",
                    method.getFullName() + "." + extra,
                    Violation.CODE_TO_MODEL,
                    "the model has no payload field '" + extra + "' for " + element);
        }
    }

    private void payload(String element, List<Model.Field> fields, @Nullable JavaClass type) {
        if (type == null) {
            return;
        }
        if (!type.isRecord()) {
            add(
                    "Payload",
                    element,
                    type.getName(),
                    Violation.MODEL_TO_CODE,
                    "a command or event is a record");
            return;
        }
        Map<String, RecordComponent> components = new java.util.HashMap<>();
        for (RecordComponent component : type.reflect().getRecordComponents()) {
            components.put(component.getName(), component);
        }
        for (Model.Field field : fields) {
            RecordComponent component = components.remove(field.name());
            if (component == null) {
                add(
                        "Payload",
                        element + "." + field.name(),
                        type.getName(),
                        Violation.MODEL_TO_CODE,
                        "the record has no component '" + field.name() + "'");
                continue;
            }
            String actual = component.getType().getSimpleName();
            if (!actual.equals(Model.className(field.type()))) {
                add(
                        "Payload",
                        element + "." + field.name(),
                        type.getName() + "." + field.name(),
                        Violation.MODEL_TO_CODE,
                        "the model says " + field.type() + ", the code has " + actual);
            }
            boolean nullable = component.getAnnotatedType().isAnnotationPresent(Nullable.class);
            if (nullable != field.optional()) {
                add(
                        "Payload",
                        element + "." + field.name(),
                        type.getName() + "." + field.name(),
                        Violation.MODEL_TO_CODE,
                        field.optional()
                                ? "the model says optional, the component is not @Nullable"
                                : "the component is @Nullable, the model does not say optional");
            }
        }
        for (String extra : components.keySet()) {
            add(
                    "Payload",
                    "-",
                    type.getName() + "." + extra,
                    Violation.CODE_TO_MODEL,
                    "the model has no payload field '" + extra + "' for " + element);
        }
    }

    // ---- Command → decider ------------------------------------------------------------------

    private void commandToDecider() {
        Map<String, List<JavaMethod>> useCases = code.useCases();
        for (Model.Decider decider : model.deciders()) {
            JavaClass type = code.deciders().get(Model.className(decider.name()));
            if (type == null) {
                continue;
            }
            Set<String> expected =
                    model.commandsOf(decider).stream()
                            .map(c -> Model.methodName(c.name()))
                            .collect(Collectors.toCollection(TreeSet::new));
            Set<String> handled = new HashSet<>();
            for (JavaMethod handler : Code.commandHandlers(type)) {
                handled.add(handler.getName());
                if (!expected.contains(handler.getName())) {
                    add(
                            "Command → decider",
                            "decider " + decider.name(),
                            handler.getFullName(),
                            Violation.CODE_TO_MODEL,
                            "a handler of the decider is named after a command that the model"
                                    + " gives this decider, "
                                    + expected
                                    + ", not "
                                    + handler.getName());
                    continue;
                }
                List<JavaMethod> useCase = useCases.getOrDefault(handler.getName(), List.of());
                if (!useCase.isEmpty()) {
                    payloadPrefix(useCase.get(0), handler);
                }
            }
            for (String command : expected) {
                if (!handled.contains(command)) {
                    add(
                            "Command → decider",
                            "command " + command.replace('_', ' '),
                            type.getName(),
                            Violation.MODEL_TO_CODE,
                            "the decider has no @CommandHandler method named " + command);
                }
            }
        }
    }

    private void payloadPrefix(JavaMethod useCase, JavaMethod handler) {
        List<JavaClass> wanted = useCase.getRawParameterTypes();
        List<JavaClass> actual = handler.getRawParameterTypes();
        boolean same = actual.size() >= wanted.size();
        for (int i = 0; same && i < wanted.size(); i++) {
            same = actual.get(i).getName().equals(wanted.get(i).getName());
        }
        if (!same) {
            add(
                    "Payload",
                    "command " + handler.getName().replace('_', ' '),
                    handler.getFullName(),
                    Violation.CODE,
                    "the handler takes the payload of its use case first, "
                            + wanted.stream().map(JavaClass::getSimpleName).toList()
                            + ", then only what the decider needs");
        }
    }

    private void commandToApplicationService() {
        Map<String, List<JavaMethod>> useCases = code.useCases();
        for (Model.Command command : model.commands()) {
            String name = Model.methodName(command.name());
            List<JavaMethod> forCommand = useCases.getOrDefault(name, List.of());
            if (forCommand.size() != 1) {
                add(
                        "Command ↔ application service",
                        "command " + command.name(),
                        forCommand.stream().map(JavaMethod::getFullName).toList().toString(),
                        Violation.MODEL_TO_CODE,
                        "there is exactly one application service with the method "
                                + name
                                + ", found "
                                + forCommand.size());
                continue;
            }
            JavaMethod useCase = forCommand.get(0);
            JavaClass decider = code.deciders().get(Model.className(command.handledBy()));
            if (decider == null) {
                continue;
            }
            Set<String> owners = handlerOwnersCalledBy(useCase);
            if (!owners.contains(decider.getSimpleName())) {
                add(
                        "Command ↔ application service",
                        "command " + command.name(),
                        useCase.getFullName(),
                        Violation.MODEL_TO_CODE,
                        "the service does not call the handler of "
                                + command.handledBy()
                                + " (handledBy)");
            }
            owners.remove(decider.getSimpleName());
            for (String other : owners) {
                add(
                        "Command ↔ application service",
                        "command " + command.name(),
                        useCase.getFullName(),
                        Violation.CODE_TO_MODEL,
                        "the service calls the handler of "
                                + other
                                + ", the model says "
                                + command.handledBy());
            }
        }
        for (JavaClass service : code.applicationServices()) {
            for (JavaMethod handler : Code.commandHandlers(service)) {
                if (!handler.getModifiers()
                        .contains(com.tngtech.archunit.core.domain.JavaModifier.PUBLIC)) {
                    add(
                            "Command ↔ application service",
                            "-",
                            handler.getFullName(),
                            Violation.CODE,
                            "the use case of a command is a public method");
                }
            }
            if (Code.commandHandlers(service).size() > 1) {
                add(
                        "Command ↔ application service",
                        "-",
                        service.getName(),
                        Violation.CODE,
                        "an application service has one use case: one @CommandHandler method");
            }
        }
        handlersOnlyThroughServices();
    }

    private Set<String> handlerOwnersCalledBy(JavaMethod useCase) {
        Set<JavaClass> deciders = new HashSet<>(code.deciders().values());
        Set<String> owners = new TreeSet<>();
        for (JavaMethodCall call : useCase.getMethodCallsFromSelf()) {
            call.getTarget()
                    .resolveMember()
                    .ifPresent(m -> {
                        if (m.isAnnotatedWith(CommandHandler.class)
                                && deciders.contains(m.getOwner())) {
                            owners.add(m.getOwner().getSimpleName());
                        }
                    });
        }
        return owners;
    }

    /** A handler is called by the application service of its command, nowhere else. */
    private void handlersOnlyThroughServices() {
        Set<JavaClass> services = code.applicationServices();
        for (JavaClass decider : code.deciders().values()) {
            for (JavaMethod handler : Code.commandHandlers(decider)) {
                for (JavaMethodCall call : handler.getCallsOfSelf()) {
                    JavaClass caller = call.getOriginOwner();
                    if (!services.contains(caller)) {
                        add(
                                "Dependencies",
                                "-",
                                caller.getName(),
                                Violation.CODE,
                                "a handler is called by the application service of its command,"
                                        + " not by "
                                        + caller.getSimpleName()
                                        + " (calls "
                                        + handler.getFullName()
                                        + ")");
                    }
                }
            }
        }
    }

    // ---- Decider → event ----------------------------------------------------------------------

    /**
     * The events of a decider are the events its handlers return: the event itself, an {@code
     * Optional} or a collection of it, or a record nested in the decider that holds events.
     */
    private void deciderToEvent() {
        for (Model.Decider decider : model.deciders()) {
            JavaClass type = code.deciders().get(Model.className(decider.name()));
            if (type == null) {
                continue;
            }
            Set<String> returned = new TreeSet<>();
            Code.commandHandlers(type).forEach(h -> returned.addAll(eventsReturnedBy(type, h)));
            Set<String> emitted = new TreeSet<>();
            model.commandsOf(decider)
                    .forEach(c -> c.emits().forEach(e -> emitted.add(Model.className(e))));
            for (String event : emitted) {
                if (!returned.contains(event)) {
                    add(
                            "Decider → event",
                            "decider " + decider.name() + " emits " + event.replace('_', ' '),
                            type.getName(),
                            Violation.MODEL_TO_CODE,
                            "no handler of the decider returns " + event);
                }
            }
            for (String event : returned) {
                if (!emitted.contains(event)) {
                    add(
                            "Decider → event",
                            "decider " + decider.name(),
                            type.getName(),
                            Violation.CODE_TO_MODEL,
                            "the decider returns "
                                    + event
                                    + ", which no emits of its command names");
                }
            }
            useCasesPublish(type);
        }
    }

    /** The application service of a command sends every event that the handler returns. */
    private void useCasesPublish(JavaClass decider) {
        Map<String, List<JavaMethod>> useCases = code.useCases();
        for (JavaMethod handler : Code.commandHandlers(decider)) {
            List<JavaMethod> useCase = useCases.getOrDefault(handler.getName(), List.of());
            if (useCase.size() != 1) {
                continue;
            }
            Set<String> published = publishedBy(useCase.get(0).getOwner());
            for (String event : eventsReturnedBy(decider, handler)) {
                if (!published.contains(event)) {
                    add(
                            "Decider → event",
                            "command " + handler.getName().replace('_', ' '),
                            useCase.get(0).getFullName(),
                            Violation.CODE,
                            "the service never calls DomainEvents.publish("
                                    + event
                                    + "), which the handler returns");
                }
            }
        }
    }

    private Set<String> eventsReturnedBy(JavaClass decider, JavaMethod handler) {
        Set<String> events = new TreeSet<>();
        collectEvents(decider, handler.getReturnType(), events, 0);
        return events;
    }

    private void collectEvents(
            JavaClass decider,
            com.tngtech.archunit.core.domain.JavaType type,
            Set<String> events,
            int depth) {
        if (depth > 3) {
            return;
        }
        if (type instanceof com.tngtech.archunit.core.domain.JavaParameterizedType parameterized) {
            parameterized
                    .getActualTypeArguments()
                    .forEach(argument -> collectEvents(decider, argument, events, depth + 1));
            return;
        }
        JavaClass raw = type.toErasure();
        if (raw.isAnnotatedWith(DomainEvent.class)) {
            events.add(raw.getSimpleName());
        } else if (raw.getEnclosingClass().map(decider::equals).orElse(false)) {
            raw.getFields().stream()
                    .filter(f ->
                            !f.getModifiers()
                                    .contains(com.tngtech.archunit.core.domain.JavaModifier.STATIC))
                    .forEach(f -> collectEvents(decider, f.getType(), events, depth + 1));
        }
    }

    private Set<String> publishedBy(JavaClass type) {
        Set<String> events = new TreeSet<>();
        for (JavaMethodCall call : type.getMethodCallsFromSelf()) {
            if (call.getTarget().getOwner().getSimpleName().equals("DomainEvents")
                    && call.getTarget().getName().equals("publish")
                    && call.getTarget().getRawParameterTypes().size() == 1) {
                events.add(call.getTarget().getRawParameterTypes().get(0).getSimpleName());
            }
        }
        for (var reference : type.getMethodReferencesFromSelf()) {
            if (reference.getTarget().getOwner().getSimpleName().equals("DomainEvents")
                    && reference.getTarget().getName().equals("publish")
                    && reference.getTarget().getRawParameterTypes().size() == 1) {
                events.add(reference.getTarget().getRawParameterTypes().get(0).getSimpleName());
            }
        }
        return events;
    }

    /** The port has one publish method for every event, and none for a supertype. */
    private void port() {
        JavaClass port = code.port().orElse(null);
        if (port == null) {
            add(
                    "Port",
                    "-",
                    code.base + ".application.DomainEvents",
                    Violation.MODEL_TO_CODE,
                    "the application has no interface DomainEvents with @SecondaryPort");
            return;
        }
        Set<String> eventNames =
                model.events().stream()
                        .map(e -> Model.className(e.name()))
                        .collect(Collectors.toSet());
        Map<String, Integer> overloads = new java.util.HashMap<>();
        for (JavaMethod method : port.getMethods()) {
            if (!method.getName().equals("publish") || method.getRawParameterTypes().size() != 1) {
                add(
                        "Port",
                        "-",
                        method.getFullName(),
                        Violation.CODE,
                        "DomainEvents has only methods publish(Event) with one parameter");
                continue;
            }
            JavaClass parameter = method.getRawParameterTypes().get(0);
            if (!parameter.isAnnotatedWith(DomainEvent.class)
                    || !eventNames.contains(parameter.getSimpleName())) {
                add(
                        "Port",
                        "-",
                        method.getFullName(),
                        Violation.CODE_TO_MODEL,
                        "publish takes one event of the model, not "
                                + parameter.getSimpleName()
                                + " (no method with a supertype such as Object or an interface)");
            } else {
                overloads.merge(parameter.getSimpleName(), 1, Integer::sum);
            }
        }
        for (String event : eventNames) {
            if (overloads.getOrDefault(event, 0) != 1) {
                add(
                        "Port",
                        "event " + event.replace('_', ' '),
                        port.getName(),
                        Violation.MODEL_TO_CODE,
                        "DomainEvents needs exactly one publish("
                                + event
                                + "), found "
                                + overloads.getOrDefault(event, 0));
            }
        }
        List<JavaClass> adapters =
                code.main.stream()
                        .filter(c -> c.isAssignableTo(port.getName()) && !c.equals(port))
                        .toList();
        for (JavaClass adapter : adapters) {
            if (!code.isAdapter(adapter)) {
                add(
                        "Port",
                        "-",
                        adapter.getName(),
                        Violation.CODE,
                        "an implementation of DomainEvents is a @SecondaryAdapter");
            }
        }
        if (adapters.isEmpty()) {
            add(
                    "Port",
                    "-",
                    port.getName(),
                    Violation.CODE,
                    "nothing implements DomainEvents: the events would go nowhere");
        }
    }

    // ---- Event → policy → command, event → read model ---------------------------------------

    private void eventToPolicyToCommand() {
        Map<String, JavaClass> policies = code.policies();
        Set<JavaClass> services = code.applicationServices();
        for (Model.Policy policy : model.policies()) {
            JavaClass type = policies.get(Model.className(policy.name()));
            if (type == null) {
                continue;
            }
            Set<String> listened = handledEvents(type, "policy " + policy.name());
            String on = Model.className(policy.on());
            if (!listened.equals(Set.of(on))) {
                add(
                        "Event → policy",
                        "policy " + policy.name() + " on " + policy.on(),
                        type.getName(),
                        Violation.MODEL_TO_CODE,
                        "the policy handles exactly the event " + on + ", it handles " + listened);
            }
            Set<String> issued = new TreeSet<>();
            for (JavaMethodCall call : type.getMethodCallsFromSelf()) {
                if (services.contains(call.getTarget().getOwner())
                        && call.getTarget()
                                .resolveMember()
                                .map(m -> m.isAnnotatedWith(CommandHandler.class))
                                .orElse(false)) {
                    issued.add(call.getTarget().getName());
                }
            }
            Set<String> expected =
                    policy.issues().stream().map(Model::methodName).collect(Collectors.toSet());
            for (String command : expected) {
                if (!issued.contains(command)) {
                    add(
                            "Policy → command",
                            "policy " + policy.name() + " issues " + command.replace('_', ' '),
                            type.getName(),
                            Violation.MODEL_TO_CODE,
                            "the policy never calls the use case "
                                    + command
                                    + " of an application service");
                }
            }
            for (String command : issued) {
                if (!expected.contains(command)) {
                    add(
                            "Policy → command",
                            "policy " + policy.name(),
                            type.getName(),
                            Violation.CODE_TO_MODEL,
                            "the policy calls the use case of "
                                    + command
                                    + ", which its issues do not name");
                }
            }
        }
    }

    private void eventToReadModel() {
        Map<String, JavaClass> readModels = code.readModels();
        for (Model.ReadModel readModel : model.readModels()) {
            JavaClass type = readModels.get(Model.className(readModel.name()));
            if (type == null) {
                continue;
            }
            Set<String> listened = handledEvents(type, "read model " + readModel.name());
            Set<String> expected =
                    readModel.from().stream().map(Model::className).collect(Collectors.toSet());
            if (!listened.equals(expected)) {
                add(
                        "Event → read model",
                        "read model " + readModel.name(),
                        type.getName(),
                        Violation.MODEL_TO_CODE,
                        "the projection handles the events "
                                + new TreeSet<>(listened)
                                + ", the model says from "
                                + new TreeSet<>(expected));
            }
            boolean rebuild =
                    type.getMethods().stream()
                            .anyMatch(m ->
                                    m.getName().equals("rebuild")
                                            && m.getRawParameterTypes().isEmpty());
            if (!rebuild) {
                add(
                        "Event → read model",
                        "read model " + readModel.name(),
                        type.getName(),
                        Violation.MODEL_TO_CODE,
                        "the read model has no method rebuild()");
            }
        }
    }

    /** The events that the handler methods of a class take; each handler is also a listener. */
    private Set<String> handledEvents(JavaClass type, String element) {
        Set<String> events = new TreeSet<>();
        for (JavaMethod handler : Code.eventHandlers(type)) {
            if (handler.getRawParameterTypes().size() != 1) {
                add(
                        "Event handler",
                        element,
                        handler.getFullName(),
                        Violation.CODE,
                        "a handler takes the event as its only parameter");
                continue;
            }
            events.add(handler.getRawParameterTypes().get(0).getSimpleName());
        }
        return events;
    }

    /** Every handler of an event, in the model or not, is also a listener of the outbox. */
    private void listeners() {
        List<JavaClass> handlers = new ArrayList<>(code.policies().values());
        handlers.addAll(code.readModels().values());
        for (JavaClass type : handlers) {
            for (JavaMethod handler : Code.eventHandlers(type)) {
                if (!Code.listens(handler)) {
                    add(
                            "Event handler",
                            "-",
                            handler.getFullName(),
                            Violation.CODE,
                            "a @DomainEventHandler is also an @ApplicationModuleListener: the"
                                    + " outbox delivers to it after the commit, and repeats it");
                }
            }
        }
    }

    // ---- Invariants ---------------------------------------------------------------------------

    private void invariants() {
        model.deciders().forEach(d -> invariants("decider " + d.name(), d.invariants()));
        model.policies().forEach(p -> invariants("policy " + p.name(), p.invariants()));
        model.readModels().forEach(r -> invariants("read model " + r.name(), r.invariants()));
    }

    private void invariants(String element, List<Model.Invariant> invariants) {
        for (Model.Invariant invariant : invariants) {
            if (!code.isTestClassNamed(invariant.test())) {
                add(
                        "Invariant",
                        element + " / " + invariant.id(),
                        "-",
                        Violation.MODEL_TO_CODE,
                        "the test class " + invariant.test() + " does not exist");
            } else {
                String nested = invariant.id().replace(' ', '_');
                if (!code.hasNestedTestClass(invariant.test(), nested)) {
                    add(
                            "Invariant",
                            element + " / " + invariant.id(),
                            invariant.test(),
                            Violation.MODEL_TO_CODE,
                            "the test class has no nested class " + nested);
                }
            }
        }
    }

    // ---- Dependencies -------------------------------------------------------------------------

    private void dependencies() {
        Set<JavaClass> serviceClasses = code.applicationServices();
        Set<JavaClass> policies = new HashSet<>(code.policies().values());
        JavaClass port = code.port().orElse(null);
        for (JavaClass type : code.main) {
            if (!type.getPackageName().startsWith(code.base + ".")
                    || type.getSimpleName().equals("package-info")) {
                continue;
            }
            publisher(type);
            if (port != null && !type.equals(port) && Code.dependsOn(type, port.getName())) {
                boolean allowed =
                        serviceClasses.contains(type)
                                || code.isAdapter(type)
                                || type.isAnnotatedWith(
                                        "org.springframework.context.annotation.Configuration");
                if (!allowed) {
                    add(
                            "Dependencies",
                            "-",
                            type.getName(),
                            Violation.CODE,
                            "only an application service, the adapter and the wiring"
                                    + " (@Configuration) depend on DomainEvents, not "
                                    + type.getSimpleName());
                }
            }
            for (JavaClass service : serviceClasses) {
                if (type.equals(service) || !Code.dependsOn(type, service.getName())) {
                    continue;
                }
                String ring = ringOf(type);
                boolean allowed = ring.equals("web") || policies.contains(type);
                if (!allowed) {
                    add(
                            "Dependencies",
                            "-",
                            type.getName(),
                            Violation.CODE,
                            "an application service is called by policies and by input adapters"
                                    + " (web), not by "
                                    + type.getSimpleName()
                                    + " in "
                                    + ring);
                }
            }
            if (type.isAnnotatedWith(Service.class) || type.isAnnotatedWith(AggregateRoot.class)) {
                accessToAggregates(type);
            }
        }
    }

    private void publisher(JavaClass type) {
        if (Code.dependsOn(type, Code.APPLICATION_EVENT_PUBLISHER) && !code.isAdapter(type)) {
            add(
                    "Dependencies",
                    "-",
                    type.getName(),
                    Violation.CODE,
                    "ApplicationEventPublisher is used only in the @SecondaryAdapter of"
                            + " DomainEvents: events go out through the port");
        }
    }

    /** A domain service gets aggregates from a repository port, it does not make or hold them. */
    private void accessToAggregates(JavaClass type) {
        if (!type.isAnnotatedWith(Service.class)) {
            return;
        }
        Set<String> aggregates = code.domainWith(AggregateRoot.class).keySet();
        type.getFields().stream()
                .filter(f -> aggregates.contains(f.getRawType().getSimpleName()))
                .forEach(f ->
                        add(
                                "Dependencies",
                                "-",
                                f.getFullName(),
                                Violation.CODE,
                                "a domain service does not hold an aggregate: it gets one from a"
                                        + " repository port"));
        for (JavaMethodCall call : type.getMethodCallsFromSelf()) {
            JavaClass owner = call.getTarget().getOwner();
            boolean isStatic =
                    call.getTarget()
                            .resolveMember()
                            .map(m ->
                                    m.getModifiers()
                                            .contains(
                                                    com.tngtech.archunit.core.domain.JavaModifier
                                                            .STATIC))
                            .orElse(false);
            if (aggregates.contains(owner.getSimpleName()) && isStatic) {
                add(
                        "Dependencies",
                        "-",
                        call.getOrigin().getFullName(),
                        Violation.CODE,
                        "a domain service does not make an aggregate: it uses a repository port"
                                + " (calls "
                                + call.getTarget().getFullName()
                                + ")");
            }
        }
        type.getConstructorCallsFromSelf().stream()
                .filter(c -> aggregates.contains(c.getTargetOwner().getSimpleName()))
                .forEach(c ->
                        add(
                                "Dependencies",
                                "-",
                                c.getOrigin().getFullName(),
                                Violation.CODE,
                                "a domain service does not make an aggregate: it uses a repository port"));
    }

    private static String ringOf(JavaClass type) {
        String rest = type.getPackageName();
        for (String ring : List.of("domain", "events", "application", "infrastructure", "web")) {
            if (rest.endsWith("." + ring) || rest.contains("." + ring + ".")) {
                return ring;
            }
        }
        return "";
    }

    // ---- Helpers ------------------------------------------------------------------------------

    private void add(
            String check, String modelElement, String codeElement, String direction, String text) {
        violations.add(new Violation(check, modelElement, codeElement, direction, text));
    }

    private static <T> Set<String> names(
            List<T> elements, java.util.function.Function<T, String> name) {
        return elements.stream().map(name).collect(Collectors.toCollection(TreeSet::new));
    }
}
