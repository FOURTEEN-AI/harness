package de.fourteen.eventstorming;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** What JSON Schema cannot say: references between elements, unique names, one command each. */
final class ModelReferences {

    private static final String CHECK = "References";

    private ModelReferences() {}

    static List<Violation> check(Model model) {
        List<Violation> violations = new ArrayList<>();
        uniqueNames(model, violations);
        for (Model.Command command : model.commands()) {
            requireDecider(model, command.name(), "handledBy", command.handledBy(), violations);
            for (String emitted : command.emits()) {
                requireEvent(model, command.name(), "emits", emitted, violations);
            }
        }
        for (Model.Policy policy : model.policies()) {
            requireEventOrImport(model, policy.name(), "on", policy.on(), violations);
            for (String issued : policy.issues()) {
                if (model.command(issued).isEmpty()) {
                    dangling(policy.name(), "issues", issued, "command", violations);
                }
            }
        }
        for (Model.ReadModel readModel : model.readModels()) {
            for (String source : readModel.from()) {
                requireEventOrImport(model, readModel.name(), "from", source, violations);
            }
        }
        for (Model.Decider decider : model.deciders()) {
            int handled = model.commandsOf(decider).size();
            if (handled != 1) {
                violations.add(
                        new Violation(
                                CHECK,
                                decider.name(),
                                "-",
                                Violation.MODEL,
                                "a decider handles exactly one command, this one handles "
                                        + handled
                                        + ": give each command its own decider"));
            }
        }
        return violations;
    }

    private static void uniqueNames(Model model, List<Violation> violations) {
        Set<String> seen = new HashSet<>();
        List<String> names = new ArrayList<>();
        model.deciders().forEach(d -> names.add(d.name()));
        model.commands().forEach(c -> names.add(c.name()));
        model.events().forEach(e -> names.add(e.name()));
        model.imports().forEach(i -> names.add(i.event()));
        model.policies().forEach(p -> names.add(p.name()));
        model.readModels().forEach(r -> names.add(r.name()));
        for (String name : names) {
            if (!seen.add(name)) {
                violations.add(
                        new Violation(
                                CHECK,
                                name,
                                "-",
                                Violation.MODEL,
                                "the name is used twice in the context: names are unique across"
                                        + " all element types"));
            }
        }
    }

    private static void requireDecider(
            Model model, String from, String edge, String to, List<Violation> violations) {
        if (model.decider(to).isEmpty()) {
            dangling(from, edge, to, "decider", violations);
        }
    }

    private static void requireEvent(
            Model model, String from, String edge, String to, List<Violation> violations) {
        if (model.event(to).isEmpty()) {
            dangling(from, edge, to, "event", violations);
        }
    }

    /** A policy or a read model may listen to an event of another context, named in imports. */
    private static void requireEventOrImport(
            Model model, String from, String edge, String to, List<Violation> violations) {
        if (model.event(to).isEmpty() && model.imported(to).isEmpty()) {
            dangling(from, edge, to, "event or import", violations);
        }
    }

    private static void dangling(
            String from, String edge, String to, String kind, List<Violation> violations) {
        violations.add(
                new Violation(
                        CHECK,
                        from,
                        "-",
                        Violation.MODEL,
                        edge
                                + " names '"
                                + to
                                + "', but the model has no "
                                + kind
                                + " of that name"));
    }
}
