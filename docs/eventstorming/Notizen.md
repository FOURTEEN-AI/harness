# EventStorming: Notizen

Generated from `eventstorming/Notizen.yaml` by `BoardTest`; do not edit. The pre-commit hook regenerates it. By hand:
`UPDATE_EVENTSTORMING_BOARD=1 ./gradlew cleanTest test --tests '*BoardTest'`, then commit this
file. `./gradlew build` fails while it differs.

Blue is a command, orange an event, yellow a decider (aggregate or domain service), purple a
policy, green a read model, a small yellow note an actor, white a UI. A decider, a policy and a
read model list their invariants with `✓`. Actor, UI and the use of a read model are
documentation; the gate does not check them. The structure of the code is in
[the domain model](../domain-model/Notizen.md).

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
    ui_Notizformular["Notizformular"]:::ui
    ui_Notizliste["Notizliste"]:::ui
    command_Notiz_erstellen["Notiz erstellen"]:::command
    command_Notiz_entfernen["Notiz entfernen"]:::command
    command_Erstellung_protokollieren["Erstellung protokollieren"]:::command
    decider_Notiz["Notiz<br/>✓ text ist nie leer"]:::decider
    decider_Notizentfernung["Notizentfernung<br/>✓ unbekannte notiz wird nicht gefunden"]:::decider
    decider_Erstellungsprotokoll["Erstellungsprotokoll<br/>✓ notiz zaehlt einmal"]:::decider
    event_Notiz_erstellt["Notiz erstellt"]:::event
    event_Notiz_entfernt["Notiz entfernt"]:::event
    event_Erstellung_protokolliert["Erstellung protokolliert"]:::event
    policy_Erstellte_Notizen_protokollieren["Erstellte Notizen protokollieren<br/>✓ doppelte zustellung aendert nichts"]:::policy
    readmodel_Notizenzahl["Notizenzahl<br/>✓ doppelte zustellung aendert nichts<br/>✓ neuaufbau gleich projektion"]:::readmodel
    actor_Schreiber --> ui_Notizformular
    ui_Notizformular --> command_Notiz_erstellen
    command_Notiz_erstellen --> decider_Notiz
    decider_Notiz --> event_Notiz_erstellt
    actor_Schreiber --> ui_Notizliste
    ui_Notizliste --> command_Notiz_entfernen
    command_Notiz_entfernen --> decider_Notizentfernung
    decider_Notizentfernung --> event_Notiz_entfernt
    command_Erstellung_protokollieren --> decider_Erstellungsprotokoll
    decider_Erstellungsprotokoll --> event_Erstellung_protokolliert
    event_Notiz_erstellt --> policy_Erstellte_Notizen_protokollieren
    policy_Erstellte_Notizen_protokollieren --> command_Erstellung_protokollieren
    event_Notiz_erstellt --> readmodel_Notizenzahl
    event_Notiz_entfernt --> readmodel_Notizenzahl
    readmodel_Notizenzahl --> actor_Schreiber
```
