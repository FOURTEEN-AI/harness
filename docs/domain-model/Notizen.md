# Domain model: Notizen

Generated from the classes of `de.fourteen.notes.notizen` by `DomainModelTest`; do not edit.
The pre-commit hook regenerates it. By hand: `UPDATE_DOMAIN_MODEL=1 ./gradlew cleanTest test --tests '*DomainModelTest'`,
then commit this file. `./gradlew build` fails while it differs.

A solid diamond is a field (the whole holds the part), a dashed arrow is a use in the
signature of an operation. The building block is the `<<stereotype>>`.

```mermaid
classDiagram
    class Anzahl {
        <<ValueObject>>
        long value
    }
    class DomainEvents {
        <<Port>>
        +publish(Notiz_erstellt) void
        +publish(Notiz_entfernt) void
        +publish(Erstellung_protokolliert) void
    }
    class Erstellte_Notizen_protokollieren {
        <<UseCases>>
        +on(Notiz_erstellt) void
    }
    class ErstellungProtokollieren {
        <<UseCases>>
        +Erstellung_protokollieren(NotizId) void
    }
    class Erstellung_protokolliert {
        <<DomainEvent>>
        long gesamt
    }
    class Erstellungsprotokoll {
        <<AggregateRoot>>
        ErstellungsprotokollId id
        ProtokollierteNotizen protokollierteNotizen
        +Erstellung_protokollieren(NotizId) Optional~Erstellung_protokolliert~
        +erstellteNotizen() Collection~NotizId~
        +gesamtzahl() Anzahl
        +id() ErstellungsprotokollId
    }
    class ErstellungsprotokollId {
        <<ValueObject>>
        long value
    }
    class ErstellungsprotokollRepository {
        <<Repository>>
        +current() Erstellungsprotokoll
        +save(Erstellungsprotokoll) void
    }
    class Notiz {
        <<AggregateRoot>>
        NotizId id
        Notiztext text
        OffsetDateTime erstelltAm
        +Notiz_erstellen(Notiztext, NotizId)$ Entscheidung
        +erstelltAm() OffsetDateTime
        +id() NotizId
        +text() Notiztext
    }
    class NotizEntfernen {
        <<UseCases>>
        +Notiz_entfernen(NotizId) void
    }
    class NotizErstellen {
        <<UseCases>>
        +Notiz_erstellen(Notiztext) Notiz
    }
    class NotizId {
        <<ValueObject>>
        long value
    }
    class NotizRepository {
        <<Repository>>
        +add(Notiz) void
        +newestFirst() List~Notiz~
        +nextId() NotizId
        +remove(NotizId) boolean
    }
    class Notiz_entfernt {
        <<DomainEvent>>
        long id
    }
    class Notiz_erstellt {
        <<DomainEvent>>
        long notizId
        String text
    }
    class NotizenAuflisten {
        <<UseCases>>
        +all() List~Notiz~
    }
    class NotizenZaehlen {
        <<UseCases>>
        +anzahl() Anzahl
    }
    class Notizentfernung {
        <<DomainService>>
        NotizRepository notizen
        +Notiz_entfernen(NotizId) Notiz_entfernt
    }
    class NotizenzahlSicht {
        <<Repository>>
        +anzahl() Anzahl
    }
    class Notiztext {
        <<ValueObject>>
        String value
        +of(String)$ Notiztext
    }
    class ProtokollierteNotizen {
        <<ValueObject>>
        Set~NotizId~ notizen
        +contains(NotizId) boolean
        +gesamt() Anzahl
        +with(NotizId) ProtokollierteNotizen
    }
    DomainEvents ..> Erstellung_protokolliert
    DomainEvents ..> Notiz_entfernt
    DomainEvents ..> Notiz_erstellt
    Erstellte_Notizen_protokollieren --> ErstellungProtokollieren
    Erstellte_Notizen_protokollieren ..> Notiz_erstellt
    ErstellungProtokollieren --> DomainEvents
    ErstellungProtokollieren --> ErstellungsprotokollRepository
    ErstellungProtokollieren ..> NotizId
    Erstellungsprotokoll *-- ErstellungsprotokollId
    Erstellungsprotokoll *-- ProtokollierteNotizen
    Erstellungsprotokoll ..> Anzahl
    Erstellungsprotokoll ..> Erstellung_protokolliert
    Erstellungsprotokoll ..> ErstellungsprotokollId
    Erstellungsprotokoll ..> NotizId
    ErstellungsprotokollRepository ..> Erstellungsprotokoll
    Notiz *-- NotizId
    Notiz *-- Notiztext
    Notiz ..> NotizId
    Notiz ..> Notiztext
    NotizEntfernen --> DomainEvents
    NotizEntfernen --> Notizentfernung
    NotizEntfernen ..> NotizId
    NotizErstellen --> DomainEvents
    NotizErstellen --> NotizRepository
    NotizErstellen ..> Notiz
    NotizErstellen ..> Notiztext
    NotizRepository ..> Notiz
    NotizRepository ..> NotizId
    NotizenAuflisten --> NotizRepository
    NotizenAuflisten ..> Notiz
    NotizenZaehlen --> NotizenzahlSicht
    NotizenZaehlen ..> Anzahl
    Notizentfernung *-- NotizRepository
    Notizentfernung ..> NotizId
    Notizentfernung ..> Notiz_entfernt
    NotizenzahlSicht ..> Anzahl
    ProtokollierteNotizen *-- NotizId
    ProtokollierteNotizen ..> Anzahl
    ProtokollierteNotizen ..> NotizId
```
