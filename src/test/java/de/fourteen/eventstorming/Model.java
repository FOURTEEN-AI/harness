package de.fourteen.eventstorming;

import java.util.List;
import java.util.Optional;

/** The EventStorming of one bounded context, as the YAML file says it. */
public record Model(
        String context,
        List<Import> imports,
        List<Decider> deciders,
        List<Command> commands,
        List<Event> events,
        List<Policy> policies,
        List<ReadModel> readModels) {

    public Model {
        imports = orEmpty(imports);
        deciders = orEmpty(deciders);
        commands = orEmpty(commands);
        events = orEmpty(events);
        policies = orEmpty(policies);
        readModels = orEmpty(readModels);
    }

    /** The Java name of an element: a space becomes an underscore. */
    public static String className(String name) {
        return name.replace(' ', '_');
    }

    public static String methodName(String name) {
        return className(name);
    }

    /** A payload field. It is required unless the model says it may be missing. */
    public record Field(String name, String type, boolean optional) {}

    /** An event of another context that this context listens to. */
    public record Import(String context, String event, List<Field> payload) {

        public Import {
            payload = orEmpty(payload);
        }
    }

    public record Invariant(String id, String rule, String test) {}

    public record Decider(String name, Kind kind, List<Invariant> invariants) {

        public enum Kind {
            aggregate,
            service
        }

        public Decider {
            invariants = orEmpty(invariants);
        }
    }

    public record Command(
            String name,
            String actor,
            String ui,
            String handledBy,
            List<String> emits,
            List<Field> payload) {

        public Command {
            emits = orEmpty(emits);
            payload = orEmpty(payload);
        }
    }

    public record Event(String name, List<Field> payload) {

        public Event {
            payload = orEmpty(payload);
        }
    }

    public record Policy(String name, String on, List<String> issues, List<Invariant> invariants) {

        public Policy {
            issues = orEmpty(issues);
            invariants = orEmpty(invariants);
        }
    }

    public record ReadModel(
            String name,
            List<String> from,
            List<String> usedBy,
            String ui,
            List<Invariant> invariants) {

        public ReadModel {
            from = orEmpty(from);
            usedBy = orEmpty(usedBy);
            invariants = orEmpty(invariants);
        }
    }

    public Optional<Decider> decider(String name) {
        return deciders.stream().filter(d -> d.name().equals(name)).findFirst();
    }

    public Optional<Event> event(String name) {
        return events.stream().filter(e -> e.name().equals(name)).findFirst();
    }

    public Optional<Import> imported(String name) {
        return imports.stream().filter(i -> i.event().equals(name)).findFirst();
    }

    public Optional<Command> command(String name) {
        return commands.stream().filter(c -> c.name().equals(name)).findFirst();
    }

    /** The commands that a decider handles; the model allows one. */
    public List<Command> commandsOf(Decider decider) {
        return commands.stream().filter(c -> c.handledBy().equals(decider.name())).toList();
    }

    private static <T> List<T> orEmpty(List<T> list) {
        return list == null ? List.of() : List.copyOf(list);
    }
}
