package de.fourteen.eventstorming;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Draws the model as a board: a Mermaid flowchart from left to right with the colors of
 * EventStorming. There is no time axis; an arrow is an edge of the model. Generated from the YAML
 * file, committed as {@code docs/eventstorming/<context>.md} so that the diff shows in the pull
 * request.
 */
public final class BoardDiagram {

    private BoardDiagram() {}

    /** The Markdown document that is committed. */
    public static String document(Model model, String yamlFile) {
        return """
        # EventStorming: %s

        Generated from `%s` by `BoardTest`; do not edit. The pre-commit hook regenerates it. By hand:
        `UPDATE_EVENTSTORMING_BOARD=1 ./gradlew cleanTest test --tests '*BoardTest'`, then commit this
        file. `./gradlew build` fails while it differs.

        Blue is a command, orange an event, yellow a decider (aggregate or domain service), purple a
        policy, green a read model, a small yellow note an actor, white a UI. A decider, a policy and a
        read model list their invariants with `✓`. Actor, UI and the use of a read model are
        documentation; the gate does not check them. The structure of the code is in
        [the domain model](../domain-model/%s.md).

        ```mermaid
        %s```
        """
                .formatted(model.context(), yamlFile, model.context(), diagram(model));
    }

    public static String diagram(Model model) {
        StringBuilder out = new StringBuilder("flowchart LR\n");
        out.append("    classDef command fill:#9ec5fe,stroke:#0a58ca,color:#000\n");
        out.append("    classDef event fill:#ffc078,stroke:#d9480f,color:#000\n");
        out.append("    classDef decider fill:#ffe066,stroke:#e67700,color:#000\n");
        out.append("    classDef policy fill:#d0bfff,stroke:#6741d9,color:#000\n");
        out.append("    classDef readmodel fill:#b2f2bb,stroke:#2b8a3e,color:#000\n");
        out.append("    classDef actor fill:#fff3bf,stroke:#e67700,color:#000\n");
        out.append("    classDef ui fill:#fff,stroke:#868e96,color:#000\n");
        out.append(
                "    classDef imported fill:#e9ecef,stroke:#868e96,stroke-dasharray:4,color:#000\n");

        Map<String, String> ids = new LinkedHashMap<>();
        Set<String> actors = new LinkedHashSet<>();
        Set<String> uis = new LinkedHashSet<>();
        model.commands()
                .forEach(c -> {
                    add(actors, c.actor());
                    add(uis, c.ui());
                });
        model.readModels().forEach(r -> r.usedBy().forEach(a -> add(actors, a)));

        List<String> nodes = new ArrayList<>();
        List<String> edges = new ArrayList<>();
        for (String actor : actors) {
            nodes.add(node(ids, "actor", actor, actor, "actor"));
        }
        for (String ui : uis) {
            nodes.add(node(ids, "ui", ui, ui, "ui"));
        }
        for (Model.Command c : model.commands()) {
            nodes.add(node(ids, "command", c.name(), c.name(), "command"));
        }
        for (Model.Decider d : model.deciders()) {
            nodes.add(
                    node(
                            ids,
                            "decider",
                            d.name(),
                            withInvariants(d.name(), d.invariants()),
                            "decider"));
        }
        for (Model.Event e : model.events()) {
            nodes.add(node(ids, "event", e.name(), e.name(), "event"));
        }
        for (Model.Import i : model.imports()) {
            nodes.add(
                    node(
                            ids,
                            "event",
                            i.event(),
                            i.event() + "<br/>(" + i.context() + ")",
                            "imported"));
        }
        for (Model.Policy p : model.policies()) {
            nodes.add(
                    node(
                            ids,
                            "policy",
                            p.name(),
                            withInvariants(p.name(), p.invariants()),
                            "policy"));
        }
        for (Model.ReadModel r : model.readModels()) {
            nodes.add(
                    node(
                            ids,
                            "readmodel",
                            r.name(),
                            withInvariants(r.name(), r.invariants()),
                            "readmodel"));
        }

        for (Model.Command c : model.commands()) {
            String command = ids.get("command:" + c.name());
            if (c.ui() != null) {
                edges.add(
                        edge(
                                c.actor() == null ? null : ids.get("actor:" + c.actor()),
                                ids.get("ui:" + c.ui())));
                edges.add(edge(ids.get("ui:" + c.ui()), command));
            } else if (c.actor() != null) {
                edges.add(edge(ids.get("actor:" + c.actor()), command));
            }
            edges.add(edge(command, ids.get("decider:" + c.handledBy())));
            for (String emitted : c.emits()) {
                edges.add(edge(ids.get("decider:" + c.handledBy()), ids.get("event:" + emitted)));
            }
        }
        for (Model.Policy p : model.policies()) {
            edges.add(edge(ids.get("event:" + p.on()), ids.get("policy:" + p.name())));
            for (String issued : p.issues()) {
                edges.add(edge(ids.get("policy:" + p.name()), ids.get("command:" + issued)));
            }
        }
        for (Model.ReadModel r : model.readModels()) {
            for (String source : r.from()) {
                edges.add(edge(ids.get("event:" + source), ids.get("readmodel:" + r.name())));
            }
            for (String actor : r.usedBy()) {
                edges.add(edge(ids.get("readmodel:" + r.name()), ids.get("actor:" + actor)));
            }
        }
        nodes.forEach(n -> out.append("    ").append(n).append('\n'));
        edges.stream()
                .filter(e -> !e.isEmpty())
                .forEach(e -> out.append("    ").append(e).append('\n'));
        return out.toString();
    }

    private static void add(Set<String> set, String value) {
        if (value != null) {
            set.add(value);
        }
    }

    private static String node(
            Map<String, String> ids, String kind, String key, String label, String style) {
        String base = kind + "_" + key.replaceAll("[^A-Za-z0-9]+", "_");
        String id = base;
        for (int n = 2; ids.containsValue(id); n++) {
            id = base + n;
        }
        ids.put(kind + ":" + key, id);
        return id + "[\"" + label.replace("\"", "'") + "\"]:::" + style;
    }

    private static String withInvariants(String name, List<Model.Invariant> invariants) {
        StringBuilder label = new StringBuilder(name);
        for (Model.Invariant invariant : invariants) {
            label.append("<br/>✓ ").append(invariant.id());
        }
        return label.toString();
    }

    private static String edge(String from, String to) {
        return from == null || to == null ? "" : from + " --> " + to;
    }
}
