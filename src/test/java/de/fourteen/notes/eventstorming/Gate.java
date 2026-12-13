package de.fourteen.notes.eventstorming;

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

    private final Model model;
    private final Code code;
    private final List<Violation> violations = new ArrayList<>();

    private Gate(Model model, Code code) {
        this.model = model;
        this.code = code;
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
        List<Violation> schema = ModelLoader.validate(modelFile);
        if (!schema.isEmpty()) {
            return schema;
        }
        Model model = ModelLoader.load(modelFile);
        List<Violation> references = ModelReferences.check(model);
        if (!references.isEmpty()) {
            return references;
        }
        Gate gate = new Gate(model, new Code(base, main, tests));
        gate.run();
        return List.copyOf(gate.violations);
    }

    private void run() {
        elements();
        roles();
        valueTypes();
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
    }

    // ---- Elements and roles -------------------------------------------------------------

    private void elements() {
        compare(
                "decider",
                names(model.deciders(), Model.Decider::name),
                code.deciders(),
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
        compare(
                "command",
                names(model.commands(), Model.Command::name),
                code.domainWith(Command.class),
                "a record with @Command in the domain ring");
        compare(
                "event",
                names(model.events(), Model.Event::name),
                code.domainWith(DomainEvent.class),
                "a record with @DomainEvent in the domain ring");
        compare(
                "policy",
                names(model.policies(), Model.Policy::name),
                code.policies(),
                "a class of the application ring with a @DomainEventHandler method");
        compare(
                "read model",
                names(model.readModels(), Model.ReadModel::name),
                code.readModels(),
                "a class with @QueryModel in the infrastructure ring");
    }

    private void compare(
            String kind, Set<String> modelNames, Map<String, JavaClass> codeTypes, String wanted) {
        for (String name : modelNames) {
            if (!codeTypes.containsKey(Model.className(name))) {
                add(
                        ELEMENTS,
                        kind + " " + name,
                        "-",
                        Violation.MODEL_TO_CODE,
                        "the code has no " + wanted + " named " + Model.className(name));
            }
        }
        Set<String> expected =
                modelNames.stream().map(Model::className).collect(Collectors.toSet());
        for (JavaClass type : codeTypes.values()) {
            if (!expected.contains(type.getSimpleName())) {
                add(
                        ELEMENTS,
                        "-",
                        type.getName(),
                        Violation.CODE_TO_MODEL,
                        "the model has no "
                                + kind
                                + " '"
                                + type.getSimpleName().replace('_', ' ')
                                + "': add it to the model or remove the class");
            }
        }
    }

    /** Every type of the domain has exactly one role of jMolecules; exceptions need none. */
    private void roles() {
        for (JavaClass type : code.ring("domain")) {
            if (type.isAssignableTo(Throwable.class)
                    || type.isAnnotation()
                    || insideException(type)) {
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
                                        + " @ValueObject, @Repository, @Service, @Command,"
                                        + " @DomainEvent or @SecondaryPort)"
                                : "a type of the domain has exactly one role, this one has "
                                        + roles);
            }
        }
    }

    /** A type nested in an exception, such as its kind, belongs to the exception. */
    private static boolean insideException(JavaClass type) {
        return type.getEnclosingClass()
                .map(outer -> outer.isAssignableTo(Throwable.class) || insideException(outer))
                .orElse(false);
    }

    private void valueTypes() {
        Map<String, JavaClass> valueObjects = code.domainWith(ValueObject.class);
        for (String type : payloadTypes()) {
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
    }

    private Set<String> payloadTypes() {
        Set<String> types = new TreeSet<>();
        model.commands().forEach(c -> c.payload().forEach(f -> types.add(f.type())));
        model.events().forEach(e -> e.payload().forEach(f -> types.add(f.type())));
        return types;
    }

    // ---- Payload ---------------------------------------------------------------------------

    private void payloads() {
        Map<String, JavaClass> commands = code.domainWith(Command.class);
        Map<String, JavaClass> events = code.domainWith(DomainEvent.class);
        for (Model.Command command : model.commands()) {
            payload(
                    "command " + command.name(),
                    command.payload(),
                    commands.get(Model.className(command.name())));
        }
        for (Model.Event event : model.events()) {
            payload(
                    "event " + event.name(),
                    event.payload(),
                    events.get(Model.className(event.name())));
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
        for (Model.Decider decider : model.deciders()) {
            JavaClass type = code.deciders().get(Model.className(decider.name()));
            if (type == null) {
                continue;
            }
            Set<String> expected =
                    model.commandsOf(decider).stream()
                            .map(c -> Model.className(c.name()))
                            .collect(Collectors.toSet());
            Set<String> handled = new HashSet<>();
            for (JavaMethod handler : Code.commandHandlers(type)) {
                String first =
                        handler.getRawParameterTypes().isEmpty()
                                ? "-"
                                : handler.getRawParameterTypes().get(0).getSimpleName();
                handled.add(first);
                if (!expected.contains(first)) {
                    add(
                            "Command → decider",
                            "decider " + decider.name(),
                            handler.getFullName(),
                            Violation.CODE_TO_MODEL,
                            "the first parameter of a handler is the command that the model gives"
                                    + " this decider, "
                                    + expected
                                    + ", not "
                                    + first);
                }
            }
            for (String command : expected) {
                if (!handled.contains(command)) {
                    add(
                            "Command → decider",
                            "command " + command.replace('_', ' '),
                            type.getName(),
                            Violation.MODEL_TO_CODE,
                            "the decider has no @CommandHandler method with "
                                    + command
                                    + " as its first parameter");
                }
            }
        }
    }

    private void commandToApplicationService() {
        Map<String, List<JavaClass>> services = code.applicationServices();
        Set<String> modelCommands =
                model.commands().stream()
                        .map(c -> Model.className(c.name()))
                        .collect(Collectors.toSet());
        for (Model.Command command : model.commands()) {
            String name = Model.className(command.name());
            List<JavaClass> forCommand = services.getOrDefault(name, List.of());
            if (forCommand.size() != 1) {
                add(
                        "Command ↔ application service",
                        "command " + command.name(),
                        forCommand.stream().map(JavaClass::getName).toList().toString(),
                        Violation.MODEL_TO_CODE,
                        "there is exactly one application service with execute("
                                + name
                                + "), found "
                                + forCommand.size());
                continue;
            }
            JavaClass service = forCommand.get(0);
            JavaClass decider = code.deciders().get(Model.className(command.handledBy()));
            if (decider == null) {
                continue;
            }
            Set<String> owners = handlerOwnersCalledBy(service);
            if (!owners.contains(decider.getSimpleName())) {
                add(
                        "Command ↔ application service",
                        "command " + command.name(),
                        service.getName(),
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
                        service.getName(),
                        Violation.CODE_TO_MODEL,
                        "the service calls the handler of "
                                + other
                                + ", the model says "
                                + command.handledBy());
            }
        }
        for (Map.Entry<String, List<JavaClass>> entry : services.entrySet()) {
            if (!modelCommands.contains(entry.getKey())) {
                entry.getValue()
                        .forEach(service ->
                                add(
                                        "Command ↔ application service",
                                        "-",
                                        service.getName(),
                                        Violation.CODE_TO_MODEL,
                                        "the model has no command "
                                                + entry.getKey().replace('_', ' ')));
            }
        }
        handlersOnlyThroughServices();
    }

    private Set<String> handlerOwnersCalledBy(JavaClass service) {
        Set<String> owners = new TreeSet<>();
        for (JavaMethodCall call : service.getMethodCallsFromSelf()) {
            call.getTarget()
                    .resolveMember()
                    .ifPresent(m -> {
                        if (m.isAnnotatedWith(CommandHandler.class)) {
                            owners.add(m.getOwner().getSimpleName());
                        }
                    });
        }
        return owners;
    }

    /** A handler is called by the application service of its command, nowhere else. */
    private void handlersOnlyThroughServices() {
        Map<String, List<JavaClass>> services = code.applicationServices();
        for (JavaClass decider : code.deciders().values()) {
            for (JavaMethod handler : Code.commandHandlers(decider)) {
                for (JavaMethodCall call : handler.getCallsOfSelf()) {
                    JavaClass caller = call.getOriginOwner();
                    boolean ofCommand =
                            services.values().stream()
                                    .flatMap(List::stream)
                                    .anyMatch(s -> s.equals(caller));
                    if (!ofCommand) {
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

    private void deciderToEvent() {
        for (Model.Decider decider : model.deciders()) {
            JavaClass type = code.deciders().get(Model.className(decider.name()));
            if (type == null) {
                continue;
            }
            Set<String> published = publishedBy(type);
            Set<String> emitted = new TreeSet<>();
            model.commandsOf(decider)
                    .forEach(c -> c.emits().forEach(e -> emitted.add(Model.className(e))));
            for (String event : emitted) {
                if (!published.contains(event)) {
                    add(
                            "Decider → event",
                            "decider " + decider.name() + " emits " + event.replace('_', ' '),
                            type.getName(),
                            Violation.MODEL_TO_CODE,
                            "the decider never calls DomainEvents.publish(" + event + ")");
                }
            }
            for (String event : published) {
                if (!emitted.contains(event)) {
                    add(
                            "Decider → event",
                            "decider " + decider.name(),
                            type.getName(),
                            Violation.CODE_TO_MODEL,
                            "the decider publishes "
                                    + event
                                    + ", which no emits of its command"
                                    + " names");
                }
            }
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
        return events;
    }

    /** The port has one publish method for every event, and none for a supertype. */
    private void port() {
        JavaClass port = code.port().orElse(null);
        if (port == null) {
            add(
                    "Port",
                    "-",
                    code.base + ".domain.DomainEvents",
                    Violation.MODEL_TO_CODE,
                    "the domain has no interface DomainEvents with @SecondaryPort");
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
        Map<String, List<JavaClass>> services = code.applicationServices();
        Map<JavaClass, String> commandOfService = new java.util.HashMap<>();
        services.forEach((command, list) -> list.forEach(s -> commandOfService.put(s, command)));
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
                JavaClass owner = call.getTarget().getOwner();
                if (call.getTarget().getName().equals("execute")
                        && commandOfService.containsKey(owner)) {
                    issued.add(commandOfService.get(owner));
                }
            }
            Set<String> expected =
                    policy.issues().stream().map(Model::className).collect(Collectors.toSet());
            for (String command : expected) {
                if (!issued.contains(command)) {
                    add(
                            "Policy → command",
                            "policy " + policy.name() + " issues " + command.replace('_', ' '),
                            type.getName(),
                            Violation.MODEL_TO_CODE,
                            "the policy never calls execute of the application service of "
                                    + command);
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
            }
        }
    }

    // ---- Dependencies -------------------------------------------------------------------------

    private void dependencies() {
        Map<String, List<JavaClass>> services = code.applicationServices();
        Set<JavaClass> serviceClasses =
                services.values().stream().flatMap(List::stream).collect(Collectors.toSet());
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
                        type.isAnnotatedWith(AggregateRoot.class)
                                || type.isAnnotatedWith(Service.class)
                                || serviceClasses.contains(type)
                                || code.isAdapter(type)
                                || type.isAnnotatedWith(
                                        "org.springframework.context.annotation.Configuration");
                if (!allowed) {
                    add(
                            "Dependencies",
                            "-",
                            type.getName(),
                            Violation.CODE,
                            "only an aggregate, a domain service, an application service, the"
                                    + " adapter and the wiring (@Configuration) depend on DomainEvents, not "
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
        for (String ring : List.of("domain", "application", "infrastructure", "web")) {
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
