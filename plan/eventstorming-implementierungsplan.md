# Implementierungsplan: EventStorming als prüfbares Domänenmodell

Fassung 2, überarbeitet nach der Diskussion zu Veröffentlichung von Events, Diagrammen und dem Beispiel in diesem Repo.

## Ziel

Das Design-level EventStorming eines Bounded Context wird zur prüfbaren Spezifikation. Ein Agent erzeugt daraus Java-Code, und ein deterministisches Build-Gate weist nach, dass Code und Modell übereinstimmen.

Erreicht ist das Ziel, wenn:

- das EventStorming als YAML-Datei im Repo liegt, schema-validiert und im Diff lesbar,
- Entwickler im Pull Request den Diff der Datei und der generierten Diagramme sehen, Fachexperten eine Board-Ansicht lesen können,
- der Build bei jeder Abweichung in beide Richtungen abbricht: Element fehlt im Code, Element fehlt im Modell, Payload weicht ab, Invariante ohne Testklasse, Domänentyp ohne Rolle, brechende Änderung eines Events,
- jede Kante (Command → Entscheider → Event → Policy → Command, Event → Read Model) durch eine Signatur im Code belegt ist, nicht nur durch Annotationen.

Nicht-Ziele:

- Fachliche Korrektheit des Modells: Das Gate prüft Konsistenz. Ob das Modell fachlich stimmt, sichert ein anderer Prozess.
- Zeitachse, External Systems und Hotspots: Sie sind nicht Teil der Darstellung.
- Semantik der Invarianten und die Bedingung, unter der ein Event ausgesendet wird: Sie sind über die verknüpfte Testklasse abgedeckt, nicht über statische Analyse.

## Getroffene Entscheidungen

| Thema | Entscheidung |
| --- | --- |
| Single Source of Truth | YAML-Datei im Repo; das Board dient nur im Workshop |
| Umfang | Eine Datei pro Bounded Context |
| Elemente | Actor, Command, Entscheider (Aggregate oder Domain Service), Event, Policy, Read Model, UI |
| Struktur | Graph aus Kanten, keine Zeitachse |
| Detailtiefe | Namen, Kanten, Payload-Felder (Name + fachlicher Typ), Invarianten als Text mit Testklasse an Entscheider, Policy und Read Model |
| Fachliche Typen | Klassen mit `@ValueObject` bilden den Katalog; das Modell referenziert sie per Name |
| Namensregel | Leerzeichen werden zu Unterstrichen: „Antrag gestellt“ → `Antrag_gestellt` |
| Nur Doku, nicht geprüft | Actor, UI, Nutzung eines Read Models durch einen Actor |
| Stack | Java + Spring Boot 4, Gradle, jMolecules, Spring Modulith |
| Zuordnung Code ↔ Modell | Annotation bestimmt die Rolle, Name die Identität |
| Emission von Events | Driven Port `DomainEvents` in der Domäne, eine Überladung `publish(E)` pro Event; jederzeit aufrufbar |
| Nachweis „Entscheider → Event“ und „Policy → Command“ | Die Überladung, die der Compiler wählt; ArchUnit liest den Aufruf. Keine Bytecode-Analyse |
| Zustellung | Outbox in derselben Transaktion wie der Zustand (Spring Modulith Event Publication Registry), mindestens einmal |
| Handler | `@DomainEventHandler` (Rolle im Gate) plus `@ApplicationModuleListener` (Zustellung, Wiederholung) |
| Idempotenz | Als Invariante mit Testklasse an jeder Policy und jedem Read Model |
| Event-Metadaten | ID und Zeitpunkt vergibt der Adapter; sie stehen in einer Hülle `EventEnvelope<E>`, nicht in der Payload |
| Read Models | Eigene Tabelle, Projektion idempotent; Neuaufbau aus dem Zustand der Aggregate, ein Test vergleicht beide Wege |
| Event-Evolution | Nur additiv; Umbenennen oder Brechen nur mit Migration der Outbox im selben Pull Request |
| Ringe | Domäne: Modell und Ports; Application: Application Service, Policies, Command-Dispatcher; Infrastructure: Adapter, Read Models |
| Ansichten | Soll: Board aus dem YAML. Ist: Struktur aus dem Code. Beide als Mermaid eingecheckt, vom Pre-commit-Hook erzeugt, vom Build geprüft |
| Ort des Gates | Als Tests unter `src/test` in diesem Repo; Extraktion in eine Bibliothek, sobald ein zweiter Context sie braucht |
| Beispiel | Die Notizen-App bekommt Events, eine Policy und ein Read Model; der Context Leistungsantrag dient als Testbeispiel für die Negativtests |
| Prüfung | Deterministisch; jeder Verstoß bricht den Build ab |
| Hoheit über das Modell | Agent ändert Modell und Code frei |
| Agent-Input | Nur Struktur und Invarianten; alles andere in anderen Formaten |

## Modellformat

Je Bounded Context gibt es eine Datei `eventstorming/<context>.yaml`, validiert gegen ein JSON Schema. Elemente referenzieren einander über den fachlichen Namen; jede Kante steht genau einmal, beim auslösenden Element.

```yaml
context: Leistungsantrag

deciders:
  - name: Antrag
    kind: aggregate          # aggregate | service
    invariants:
      - id: nur-entwurf-einreichbar
        rule: Ein Antrag kann nur im Zustand Entwurf eingereicht werden.
        test: Antrag_einreichen_Test

commands:
  - name: Antrag einreichen
    actor: Versicherter      # nur Doku
    ui: Antragsformular      # nur Doku
    handledBy: Antrag
    emits: [Antrag eingereicht]
    payload:
      - { name: antragsnummer, type: Antragsnummer }

events:
  - name: Antrag eingereicht
    payload:
      - { name: antragsnummer, type: Antragsnummer }
      - { name: eingereichtAm, type: Zeitpunkt }

policies:
  - name: Eingereichte Anträge prüfen
    on: Antrag eingereicht
    issues: [Antrag prüfen]
    invariants:
      - id: doppelte-zustellung-aendert-nichts
        rule: Zweimal zugestellt, löst die Policy das Command nur einmal aus.
        test: Eingereichte_Anträge_prüfen_Test

readModels:
  - name: Offene Anträge
    from: [Antrag eingereicht]
    usedBy: [Sachbearbeiter] # nur Doku
    invariants:
      - id: doppelte-zustellung-aendert-nichts
        rule: Zweimal zugestellt, ändert die Projektion den Zustand nicht.
        test: Offene_Anträge_Idempotenz_Test
      - id: neuaufbau-gleich-projektion
        rule: Der Neuaufbau aus den Aggregaten ergibt denselben Zustand wie die Projektion der Events.
        test: Offene_Anträge_Neuaufbau_Test
```

Das JSON Schema legt fest:

- Pflichtfelder und erlaubte Werte je Elementtyp,
- eindeutige Namen je Elementtyp und Context,
- erlaubte Zeichen in Namen, damit die Namensregel gültige Java-Bezeichner ergibt,
- mindestens eine Invariante mit Testklasse an jeder Policy und jedem Read Model.

Referenzen zwischen Elementen (`handledBy`, `emits`, `on`, `issues`, `from`) kann JSON Schema nicht auflösen. Die prüft das Gate als ersten Schritt.

## Code-Konventionen

jMolecules-Annotationen tragen die Rolle, der Klassenname trägt die Identität (nach der Namensregel). Die Annotationen sind Behauptungen; das Gate prüft sie gegen die Signaturen im Code.

| Modellelement | Code | Kante belegt durch |
| --- | --- | --- |
| Entscheider (Aggregate) | Domäne: Klasse mit `@AggregateRoot`, ein Feld oder eine Methode mit `@Identity`. Handler-Methode `handle(Command, DomainEvents)` | – |
| Entscheider (Service) | Domäne: Klasse mit jMolecules-`@Service`, `DomainEvents` per Konstruktor. Wiring über `@Component` | – |
| Command | Domäne: Record mit `@Command` | Handler-Methode mit `@CommandHandler` nimmt das Command als ersten Parameter |
| Event | Domäne: Record mit `@DomainEvent` | Der Entscheider ruft die Überladung `publish(E)` des Ports auf |
| `EventEnvelope<E>` | Eigenes Package `de.fourteen.notes.eventing` außerhalb der Ringe: generischer Record mit ID, Zeitpunkt und Event, ohne Fachwissen und nur mit JDK-Imports. Application (Policies) und Infrastructure (Adapter, Read Models) dürfen es importieren, die Domäne nicht und sie braucht es nicht | – |
| Port `DomainEvents` | Domäne: Interface mit `@SecondaryPort`, je Event genau eine Methode `publish(E)` | Gate: je Event genau eine Überladung, keine Methode mit Obertyp (`Event`, `Object`) |
| Adapter `DomainEvents` | Infrastructure: Klasse mit `@SecondaryAdapter`; legt das Event mit ID und Zeitpunkt in eine `EventEnvelope<E>` und veröffentlicht sie über `ApplicationEventPublisher` in der laufenden Transaktion | – |
| Port `CommandDispatcher` | Application: Interface, je Command genau eine Methode `dispatch(C)` | wie bei `DomainEvents` |
| Policy | Application: Klasse; Methode mit `@DomainEventHandler` und `@ApplicationModuleListener`, nimmt `EventEnvelope<E>` | Typparameter von `EventEnvelope` passt zu `on`; Policy ruft die Überladung `dispatch(C)` des Dispatchers auf |
| Read Model | Infrastructure: Klasse mit `@QueryModel`, eigene Tabelle; Projektionsmethode mit `@DomainEventHandler` und `@ApplicationModuleListener`; eine Methode für den Neuaufbau | Typparameter von `EventEnvelope` passt zu `from` |
| Fachlicher Typ | Domäne: Klasse mit `@ValueObject` | Payload-Feld hat diesen Typ |
| Invariante | Testklasse mit dem Namen aus `test` | Klasse existiert |

Regeln für Emission und Zustellung:

1. Events werden nur über den Port `DomainEvents` ausgesendet. `ApplicationEventPublisher` kommt nur im Adapter in Infrastructure vor.
2. Der Port hat je Event genau eine Überladung und keine Methode mit einem Obertyp. Für den `CommandDispatcher` gilt dasselbe je Command.
3. Nur Klassen mit `@AggregateRoot` oder jMolecules-`@Service` hängen von `DomainEvents` ab. Nur Policies hängen vom `CommandDispatcher` ab. Wo im Entscheider der Aufruf steht, ist gleichgültig.
4. Handler werden nur über den generischen Application Service aufgerufen. Er öffnet die Transaktion und kennt zwei Pfade:
   - Aggregate: laden, Handler aufrufen, speichern.
   - Service: Handler direkt aufrufen. Der Service holt und speichert Aggregate selbst und nur über Repository-Ports; das Gate prüft das.
5. Der Adapter schreibt das Event in derselben Transaktion in die Outbox. Ein Rollback verwirft es mit; zugestellt wird nach dem Commit, mindestens einmal, mit Wiederholung unvollständiger Zustellungen.
6. Jeder Typ im Domänen-Package trägt genau eine jMolecules-Rolle, ausgenommen Exceptions. Im Application-Package ergibt sich die Rolle aus dem Ring (`@ApplicationRing`); dort tragen nur Policies zusätzlich `@DomainEventHandler` an der Methode.
7. Ein Event wird nur additiv geändert: neue Felder sind optional, nichts wird entfernt oder im Typ geändert. Umbenennen oder Brechen geht nur mit einer Migration der Outbox im selben Pull Request.

Zur Namensregel: Payload-Felder heißen im Code wie im Modell. Klassennamen folgen der Regel „Leerzeichen → Unterstrich“.

Zur Nebenläufigkeit: Eine Policy läuft in einer eigenen Transaktion. Ihr Command ist ein neuer Durchlauf durch den Application Service und erzeugt wieder Events in der Outbox. Schlägt er fehl, wiederholt Modulith die Zustellung; deshalb muss jede Policy idempotent sein.

## Prüfungen (Gate)

Das Gate ist ein Testmodul, das in `./gradlew build` läuft und bei jedem Verstoß den Build abbricht. Es baut zwei Graphen, einen aus der YAML-Datei und einen aus dem Code, und vergleicht sie in beide Richtungen.

| Prüfung | Verstoß | Technik |
| --- | --- | --- |
| Schema | Datei verletzt das JSON Schema | JSON-Schema-Validator |
| Referenzen | `handledBy`, `emits`, `on`, `issues`, `from` zeigen ins Leere | Eigener Check im Modellgraphen |
| Elemente | Element fehlt im Code oder fehlt im Modell | ArchUnit: Annotationen + Namensregel |
| Rolle | Typ im Domänen-Package ohne jMolecules-Rolle (Exceptions ausgenommen) | ArchUnit |
| jMolecules-Regeln | Verstoß gegen DDD-Regeln (z. B. `@Identity`), die Onion-Ringe oder die Hexagonal-Regeln | `JMoleculesDddRules`, `ensureOnionSimple`, `ensureHexagonal` |
| Command → Entscheider | Handler-Parameter passt nicht zur Kante `handledBy` | ArchUnit: Methodensignatur |
| Entscheider → Event | Der Entscheider ruft eine Überladung von `publish` auf, die nicht in `emits` steht, oder ein Event aus `emits` wird nie ausgesendet | ArchUnit: Aufrufe der Port-Überladungen |
| Port-Vollständigkeit | Event ohne Überladung, Überladung ohne Event, Methode mit Obertyp | ArchUnit |
| Event → Policy → Command | Typparameter der Hülle passt nicht zu `on`, oder die Policy ruft eine Überladung des Dispatchers auf, die nicht in `issues` steht | ArchUnit |
| Event → Read Model | Projektionsmethoden passen nicht zu `from` | ArchUnit: Methodensignatur |
| Payload | Feldname oder fachlicher Typ weicht ab | Reflection auf Record-Komponenten |
| Fachlicher Typ | Typ im Modell ist keine `@ValueObject`-Klasse | ArchUnit |
| Invariante | Testklasse aus `test` existiert nicht (an Entscheider, Policy, Read Model) | Klassensuche im Test-Classpath |
| Abhängigkeiten | `ApplicationEventPublisher` außerhalb des Adapters; `DomainEvents` oder `CommandDispatcher` an der falschen Stelle; Handler-Aufruf am Application Service vorbei; Service greift an einem Repository-Port vorbei auf Aggregate zu | ArchUnit |
| Event-Evolution | Event gegenüber dem Basisbranch umbenannt, entfernt, im Typ geändert oder mit neuem Pflichtfeld, ohne Migration der Outbox im selben Pull Request | Vergleich der Modell-Datei mit `origin/main` |
| Generierte Dateien | Eingecheckte Ansicht weicht von der Generierung ab | Vergleich nach Generierung |

Die Ausgabe nennt pro Verstoß Modellelement, Code-Element und Richtung, damit der Agent ihn ohne Rückfrage beheben kann.

Die Prüfung der Event-Evolution braucht im Build Zugriff auf den Basisbranch. In CI holt ein Fetch ihn, lokal dient `origin/main`.

## Ansichten

Zwei Ansichten, beide als Mermaid-Markdown eingecheckt, damit der Diagramm-Diff im Pull Request steht.

| Ansicht | Quelle | Zeigt | Zielgruppe |
| --- | --- | --- | --- |
| Board (Soll) | YAML | Commands, Events, Entscheider, Policies, Read Models, Invarianten, Payload auf Wunsch | Fachexperten, Reviewer |
| Struktur (Ist) | Kompilierter Code | Aggregate, Value Objects, Repositories, Use Cases, Felder, Operationen, Beziehungen | Reviewer |

Die Struktur-Ansicht gibt es im Repo schon: `docs/domain-model.md`, erzeugt von `DomainModelTest` (siehe README). Sie wird nicht im YAML dupliziert.

Board:

- Ein Mermaid-`flowchart LR` mit Klassen für die Farben: Command blau, Event orange, Entscheider gelb, Policy lila, Read Model grün, Actor klein gelb, UI weiß.
- Layout als gerichteter Graph, da es keine Zeitachse gibt; Flüsse laufen von links nach rechts.
- Invarianten erscheinen am Entscheider, an der Policy und am Read Model.
- Der bestehende Diagramm-Check (`.github/diagrams.sh`) rendert jeden Block und bricht bei einem Fehler ab.

Aktualität:

- Der Pre-commit-Hook erzeugt beide Ansichten neu, wenn `eventstorming/*.yaml`, Domäne, Application oder ein Generator gestaged sind, und nimmt sie in den Commit auf. Er arbeitet auf dem Arbeitsverzeichnis, ein teilweise gestagter Commit enthält die Ansicht also vollständig.
- Das Gate in CI ist die harte Sperre für alle, die den Hook umgehen.
- Grenzen von Mermaid: weniger Kontrolle über Layout und Stil als ELK oder Graphviz, bei großen Contexts schnell unübersichtlich. Zeigt der Pilot, dass es nicht reicht, kommt ein SVG-Generator dazu.

## Geprüft im Repo

Zwei Annahmen des Plans sind an diesem Repo (Spring Boot 4.2.0, Gradle) mit einem Wegwerf-Spike geprüft. Der Spike ist verworfen.

- **Spring Modulith 2.2.0** läuft mit Spring Boot 4.2.0. Ein Event, in einer Transaktion veröffentlicht, wird nach dem Commit an einen `@ApplicationModuleListener` zugestellt; die Registry in `event_publication` vermerkt die Zustellung als abgeschlossen. Ein Event aus einer zurückgerollten Transaktion wird nicht zugestellt. Das Schema legt `spring.modulith.events.jdbc.schema-initialization.enabled=true` an.
- **Hexagonal und Onion zugleich:** `@SecondaryPort` und `@SecondaryAdapter` aus `jmolecules-hexagonal-architecture` laufen neben den Ringen aus `jmolecules-onion-architecture`. `JMoleculesDddRules.all()`, `ensureOnionSimple()` und `ensureHexagonal()` sind zusammen grün. Ein Negativfall der Hexagonal-Regel ist noch nicht geprüft.

## Umsetzungsschritte

Die Reihenfolge baut erst eine von Hand geschriebene Referenz und das Gate, danach den Agenten. So ist das Gate geprüft, bevor es generierten Code beurteilt.

1. **Schema und Beispielmodell.** JSON Schema schreiben, ein Context der Notizen-App in YAML: Entscheider `Notiz`, Commands `Notiz erstellen` und `Notiz löschen`, Events, eine Policy, ein Read Model (z. B. Zähler). Ergebnis: Schema-Validierung läuft im Build.
2. **Modell-Parser.** YAML einlesen, Referenzen auflösen, Namensregel anwenden, Modellgraph aufbauen. Ergebnis: Referenzfehler brechen den Build ab.
3. **Referenzimplementierung von Hand.** Das Beispielmodell mit jMolecules umsetzen: Port `DomainEvents` mit Überladungen, Adapter mit `EventEnvelope`, Outbox über Spring Modulith, Policy, Read Model mit Neuaufbau, generischer Application Service mit zwei Pfaden, Testklassen für alle Invarianten. Ergebnis: Konventionen sind an echtem Code belegt.
4. **Gate, statischer Teil.** ArchUnit-Regeln für Elemente, Rollen, Signaturen, Überladungen, Payload, fachliche Typen, Invarianten-Testklassen und Abhängigkeiten, dazu die jMolecules-Regeln. Ergebnis: Referenzimplementierung ist grün.
5. **Gate, Evolution und generierte Dateien.** Vergleich der Modell-Datei mit dem Basisbranch; Vergleich der eingecheckten Ansichten mit der Generierung. Ergebnis: Brechende Änderungen und veraltete Ansichten brechen den Build ab.
6. **Negativtests für das Gate.** Pro Verstoßart eine absichtlich kaputte Variante von Modell oder Code, als Fixtures im Testcode; der Context Leistungsantrag aus dem Modellformat dient als zweites Beispiel. Jede Variante muss den Build abbrechen. Ergebnis: Das Gate erkennt alle Verstoßarten aus dem Abschnitt Ziel.
7. **Agent-Anbindung.** Anweisungen für den Agenten (Konventionen, Namensregel, Gate als Feedback-Schleife); Gate-Ausgabe so formuliert, dass der Agent sie direkt umsetzt. Ergebnis: Der Agent erzeugt das Beispielmodell neu, bis das Gate grün ist.
8. **Board-Generator und Hook.** Mermaid-Board aus der YAML-Datei, Pre-commit-Hook für beide Ansichten. Ergebnis: Reviewer und Fachexperten lesen das Beispielmodell als Diagramm im Pull Request.
9. **Pilot.** Ein realer Bounded Context, vom Workshop bis zum grünen Gate. Ergebnis: Liste der Lücken in Schema, Konventionen und Gate.

## Offene Punkte und Risiken

Offen:

- [ ] Negativtest für die Hexagonal-Regel von jMolecules (greift sie, oder ist sie hier wirkungslos?).
- [ ] Das Package `eventing` außerhalb der Ringe: `OnionArchitectureTest` (`every_class_lives_in_a_ring`) und die Onion-Regel von jMolecules müssen es zulassen; prüfen, wie `ensureOnionSimple` Klassen außerhalb der Ringe behandelt.
- [ ] `EventEnvelope<E>` als Parameter der Handler: Zustellung und Typauflösung durch Modulith bei einem generischen Typ prüfen; das Gate entpackt den Typparameter.
- [ ] Aufbewahrung abgeschlossener Einträge in `event_publication` (Wachstum der Tabelle).
- [ ] Wenn ein zweiter Context das Gate braucht: Extraktion in eine Bibliothek, Schnittstelle mit Modell-Pfad und Basis-Package als Parameter.
- [ ] Mehrere Contexts: Events über Contexts hinweg, Modulith zeigt nur den Prozess.

Risiken:

- **Konsistenz statt Fachlichkeit.** Der Agent darf Modell und Code ändern. Ein fachlich falsches, aber konsistentes Modell lässt das Gate durch.
- **Bedingte Events.** Die Überladung zeigt, dass ein Event ausgesendet werden kann, nicht unter welcher Bedingung. Das deckt nur die Testklasse der Invariante ab.
- **Test vorhanden heißt nicht Invariante geprüft.** Die Prüfung verlangt nur die Testklasse, nicht ihren Inhalt. Das gilt auch für die Idempotenz.
- **Zwei Wege zum Read Model.** Projektion und Neuaufbau können auseinanderlaufen; nur der Vergleichstest als Invariante fängt das.
- **Mindestens einmal.** Doppelte Zustellung ist möglich, wenn ein Handler erfolgreich war und das Abhaken scheitert. Sicherheit gibt allein die Idempotenz der Handler.
- **Lambdas und Streams.** Ein Aufruf im Lambda zählt für ArchUnit zur umgebenden Klasse und bleibt sichtbar. Wo er steht, und ob er überhaupt erreicht wird, prüft das Gate nicht.
