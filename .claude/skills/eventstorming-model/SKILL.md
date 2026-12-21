---
name: eventstorming-model
description: Change the EventStorming model of a bounded context (eventstorming/<context>.yaml), or the domain or application code that it describes. Use before any such change, and when the EventStormingGate or the EventStorming tests report a finding.
---

# EventStorming model

`eventstorming/<context>.yaml` is the specification of a bounded context, and the build checks that
the code says the same.

1. Before you change the model, the domain or the application, read `eventstorming/README.md`: the
   naming rule, the conventions, and the loop with the gate.
2. Run the gate: `./gradlew test --tests '*EventStormingGate*'`.
3. Fix what a finding says, in the code or in the model, whichever is wrong.

Never weaken the gate or the model to make it pass. A finding that looks wrong is a question for the
user, not something to silence.
