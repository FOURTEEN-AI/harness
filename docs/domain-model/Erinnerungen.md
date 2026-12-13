# Domain model: Erinnerungen

Generated from the classes of `de.fourteen.erinnerungen` by `DomainModelTest`; do not edit.
The pre-commit hook regenerates it. By hand: `UPDATE_DOMAIN_MODEL=1 ./gradlew cleanTest test --tests '*DomainModelTest'`,
then commit this file. `./gradlew build` fails while it differs.

A solid diamond is a field (the whole holds the part), a dashed arrow is a use in the
signature of an operation. The building block is the `<<stereotype>>`.

```mermaid
classDiagram
    class DomainEvents {
        <<Port>>
        +publish(Erinnerung_geplant) void
        +publish(Erinnerung_verworfen) void
    }
    class Erinnerung {
        <<AggregateRoot>>
        ErinnerungId id
        Erinnerungsziel ziel
        +Erinnerung_planen(Erinnerungsziel, ErinnerungId, DomainEvents)$ Erinnerung
        +id() ErinnerungId
        +ziel() Erinnerungsziel
    }
    class ErinnerungId {
        <<ValueObject>>
        long value
    }
    class ErinnerungPlanen {
        <<UseCases>>
        +Erinnerung_planen(Erinnerungsziel) void
    }
    class ErinnerungRepository {
        <<Repository>>
        +add(Erinnerung) void
        +nextId() ErinnerungId
        +removeOf(NotizId) List~Erinnerung~
    }
    class Erinnerung_geplant {
        <<DomainEvent>>
        ErinnerungId erinnerungId
        Erinnerungsziel ziel
    }
    class Erinnerung_verworfen {
        <<DomainEvent>>
        ErinnerungId erinnerungId
    }
    class ErinnerungenVerwerfen {
        <<UseCases>>
        +Erinnerungen_verwerfen(NotizId) void
    }
    class Erinnerungen_zu_entfernter_Notiz_verwerfen {
        <<UseCases>>
        +on(Notiz_entfernt) void
    }
    class Erinnerungsverwerfung {
        <<DomainService>>
        ErinnerungRepository erinnerungen
        DomainEvents ereignisse
        +Erinnerungen_verwerfen(NotizId) void
    }
    class Erinnerungsziel {
        <<ValueObject>>
        NotizId notiz
        Zeitpunkt zeitpunkt
    }
    class NotizId {
        <<ValueObject>>
        long value
    }
    class Zeitpunkt {
        <<ValueObject>>
        Instant wert
    }
    DomainEvents ..> Erinnerung_geplant
    DomainEvents ..> Erinnerung_verworfen
    Erinnerung *-- ErinnerungId
    Erinnerung *-- Erinnerungsziel
    Erinnerung ..> DomainEvents
    Erinnerung ..> ErinnerungId
    Erinnerung ..> Erinnerungsziel
    ErinnerungPlanen --> DomainEvents
    ErinnerungPlanen --> ErinnerungRepository
    ErinnerungPlanen ..> Erinnerungsziel
    ErinnerungRepository ..> Erinnerung
    ErinnerungRepository ..> ErinnerungId
    ErinnerungRepository ..> NotizId
    Erinnerung_geplant *-- ErinnerungId
    Erinnerung_geplant *-- Erinnerungsziel
    Erinnerung_verworfen *-- ErinnerungId
    ErinnerungenVerwerfen --> Erinnerungsverwerfung
    ErinnerungenVerwerfen ..> NotizId
    Erinnerungen_zu_entfernter_Notiz_verwerfen --> ErinnerungenVerwerfen
    Erinnerungsverwerfung *-- DomainEvents
    Erinnerungsverwerfung *-- ErinnerungRepository
    Erinnerungsverwerfung ..> NotizId
    Erinnerungsziel *-- NotizId
    Erinnerungsziel *-- Zeitpunkt
```
