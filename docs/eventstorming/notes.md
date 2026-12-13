# EventStorming: Notes

Generated from `eventstorming/notes.yaml` by `BoardTest`; do not edit. The pre-commit hook regenerates it. By hand:
`UPDATE_EVENTSTORMING_BOARD=1 ./gradlew cleanTest test --tests '*BoardTest'`, then commit this
file. `./gradlew build` fails while it differs.

Blue is a command, orange an event, yellow a decider (aggregate or domain service), purple a
policy, green a read model, a small yellow note an actor, white a UI. A decider, a policy and a
read model list their invariants with `✓`. Actor, UI and the use of a read model are
documentation; the gate does not check them. The structure of the code is in
[the domain model](../domain-model.md).

```mermaid
flowchart LR
    classDef command fill:#9ec5fe,stroke:#0a58ca,color:#000
    classDef event fill:#ffc078,stroke:#d9480f,color:#000
    classDef decider fill:#ffe066,stroke:#e67700,color:#000
    classDef policy fill:#d0bfff,stroke:#6741d9,color:#000
    classDef readmodel fill:#b2f2bb,stroke:#2b8a3e,color:#000
    classDef actor fill:#fff3bf,stroke:#e67700,color:#000
    classDef ui fill:#fff,stroke:#868e96,color:#000
    actor_Writer["Writer"]:::actor
    ui_Note_form["Note form"]:::ui
    ui_Note_list["Note list"]:::ui
    command_Create_note["Create note"]:::command
    command_Delete_note["Delete note"]:::command
    command_Record_creation["Record creation"]:::command
    decider_Note["Note<br/>✓ text is never blank"]:::decider
    decider_Note_removal["Note removal<br/>✓ unknown note is not found"]:::decider
    decider_Creation_record["Creation record<br/>✓ note counts once"]:::decider
    event_Note_created["Note created"]:::event
    event_Note_deleted["Note deleted"]:::event
    event_Creation_recorded["Creation recorded"]:::event
    policy_Record_created_notes["Record created notes<br/>✓ double delivery changes nothing"]:::policy
    readmodel_Note_count["Note count<br/>✓ double delivery changes nothing<br/>✓ rebuild equals projection"]:::readmodel
    actor_Writer --> ui_Note_form
    ui_Note_form --> command_Create_note
    command_Create_note --> decider_Note
    decider_Note --> event_Note_created
    actor_Writer --> ui_Note_list
    ui_Note_list --> command_Delete_note
    command_Delete_note --> decider_Note_removal
    decider_Note_removal --> event_Note_deleted
    command_Record_creation --> decider_Creation_record
    decider_Creation_record --> event_Creation_recorded
    event_Note_created --> policy_Record_created_notes
    policy_Record_created_notes --> command_Record_creation
    event_Note_created --> readmodel_Note_count
    event_Note_deleted --> readmodel_Note_count
    readmodel_Note_count --> actor_Writer
```
