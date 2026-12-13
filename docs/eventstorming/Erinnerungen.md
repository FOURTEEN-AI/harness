# EventStorming: Erinnerungen

Generated from `eventstorming/Erinnerungen.yaml` by `BoardTest`; do not edit. The pre-commit hook regenerates it. By hand:
`UPDATE_EVENTSTORMING_BOARD=1 ./gradlew cleanTest test --tests '*BoardTest'`, then commit this
file. `./gradlew build` fails while it differs.

Blue is a command, orange an event, yellow a decider (aggregate or domain service), purple a
policy, green a read model, a small yellow note an actor, white a UI. A decider, a policy and a
read model list their invariants with `✓`. Actor, UI and the use of a read model are
documentation; the gate does not check them. The structure of the code is in
[the domain model](../domain-model/Erinnerungen.md).

```mermaid
flowchart LR
    classDef command fill:#9ec5fe,stroke:#0a58ca,color:#000
    classDef event fill:#ffc078,stroke:#d9480f,color:#000
    classDef decider fill:#ffe066,stroke:#e67700,color:#000
    classDef policy fill:#d0bfff,stroke:#6741d9,color:#000
    classDef readmodel fill:#b2f2bb,stroke:#2b8a3e,color:#000
    classDef actor fill:#fff3bf,stroke:#e67700,color:#000
    classDef ui fill:#fff,stroke:#868e96,color:#000
    classDef imported fill:#e9ecef,stroke:#868e96,stroke-dasharray:4,color:#000
    actor_Schreiber["Schreiber"]:::actor
    ui_Notizliste["Notizliste"]:::ui
    command_Erinnerung_planen["Erinnerung planen"]:::command
    command_Erinnerungen_verwerfen["Erinnerungen verwerfen"]:::command
    decider_Erinnerung["Erinnerung<br/>✓ zeitpunkt liegt in der zukunft"]:::decider
    decider_Erinnerungsverwerfung["Erinnerungsverwerfung<br/>✓ nur erinnerungen der notiz"]:::decider
    event_Erinnerung_geplant["Erinnerung geplant"]:::event
    event_Erinnerung_verworfen["Erinnerung verworfen"]:::event
    event_Notiz_entfernt["Notiz entfernt<br/>(Notizen)"]:::imported
    policy_Erinnerungen_zu_entfernter_Notiz_verwerfen["Erinnerungen zu entfernter Notiz verwerfen<br/>✓ doppelte zustellung aendert nichts"]:::policy
    readmodel_Geplante_Erinnerungen["Geplante Erinnerungen<br/>✓ doppelte zustellung aendert nichts<br/>✓ neuaufbau gleich projektion"]:::readmodel
    actor_Schreiber --> ui_Notizliste
    ui_Notizliste --> command_Erinnerung_planen
    command_Erinnerung_planen --> decider_Erinnerung
    decider_Erinnerung --> event_Erinnerung_geplant
    command_Erinnerungen_verwerfen --> decider_Erinnerungsverwerfung
    decider_Erinnerungsverwerfung --> event_Erinnerung_verworfen
    event_Notiz_entfernt --> policy_Erinnerungen_zu_entfernter_Notiz_verwerfen
    policy_Erinnerungen_zu_entfernter_Notiz_verwerfen --> command_Erinnerungen_verwerfen
    event_Erinnerung_geplant --> readmodel_Geplante_Erinnerungen
    event_Erinnerung_verworfen --> readmodel_Geplante_Erinnerungen
    readmodel_Geplante_Erinnerungen --> actor_Schreiber
```
