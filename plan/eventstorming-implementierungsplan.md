# Implementierungsplan: EventStorming als prüfbares Domänenmodell

Fassung 9, nach der Umsetzung. Gegenüber Fassung 8 geändert: Das Fixture für `imports` ist `Auszahlung` (hört `Antrag geprüft` von `Leistungsantrag`), nicht mehr eine zweite Fassung von `Erinnerungen`; kein Fixture hängt mehr am Produkt. Der Start der Anwendung ist `de.fourteen.Application`, kein Teil von Notizen mehr, und scannt alle Contexts ohne feste Namen. Ein einziger `EventStormingGateTest` prüft jeden Context (Modell `eventstorming/<Context>.yaml`, Package `de.fourteen.<context klein>`, Nachbarn aus `imports`); die handgeschriebenen Gate-Tests pro Context entfallen. Die Extraktion in eine Bibliothek wartet auf ein zweites Projekt. Gegenüber Fassung 7 geändert: Decider-Stil. Ein Handler sendet kein Event mehr, er gibt seine Events zurück (`E`, `Optional<E>`, `List<E>` oder ein in das Aggregate verschachtelter Record aus Aggregate und Event); der Application Service sendet sie über den Port `DomainEvents`, der deshalb im Application-Ring liegt. Das Gate liest `emits` aus den Rückgabetypen und prüft, dass der Application Service jedes zurückgegebene Event sendet. Gegenüber Fassung 6 geändert: Ein Context kann Events eines anderen Contexts hören (`imports` im Format, Prüfung gegen Modell und Code des Nachbarn); das Package eines Contexts ist `de.fourteen.<context klein>` (`de.fourteen.notizen`), die Datei heißt `<Context>.yaml` (`Notizen.yaml`), beides prüft das Gate; Gate und seine Tests liegen in `de.fourteen.eventstorming`. Gegenüber Fassung 5 geändert: Das Domänenmodell des Beispiels ist deutsch (Context `Notizen`, `Notiz`, `Notiz erstellen`, `Erstellungsprotokoll` und so weiter); die Namen im Code folgen. Gegenüber Fassung 4 geändert: Ein Command ist eine `@CommandHandler`-Methode, kein Typ mehr (kein `@Command`-Record, kein `execute`); Aggregate und Entities sind veränderlich, Value Objects unveränderlich, geprüft von einem ArchUnit-Test; Invarianten-IDs in Worten ohne Bindestriche; das Beispiel heißt `Erstellungsprotokoll` statt `Activity`. Gegenüber Fassung 3 gilt weiter: keine `EventEnvelope` (Ergebnis des Spikes), Wiring über `@Configuration`, Handler mit zusätzlichem ID-Parameter bei neuen Aggregaten, `DomainEvents` auch für Application Services und Wiring erlaubt, Namen des Beispiels deutsch (Fassung 5: englisch), optionale Felder im Format. Stand der Schritte steht am Ende.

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
| Namensregel | Leerzeichen werden zu Unterstrichen: „Antrag gestellt“ → `Antrag_gestellt`. Umlaute sind erlaubt. Namen sind über alle Elementtypen eines Contexts eindeutig |
| Command und Entscheider | Jeder Command ist ein Use Case. Ein Entscheider behandelt genau einen Command; dadurch ist die Kante Command → Event je Entscheider exakt prüfbar |
| Command im Code | Eine Methode, kein Typ: Die öffentliche `@CommandHandler`-Methode eines Application Service ist der Use Case, die `@CommandHandler`-Methode des Entscheiders sein Handler. Beide heißen wie der Command (Namensregel, auch in Groß- und Kleinschreibung: „Notiz entfernen“ → `Notiz_entfernen`); die Parameter des Use Case sind die Payload |
| Veränderlichkeit | Aggregate und Entities sind veränderlich, Value Objects unveränderlich. Ein ArchUnit-Test prüft das und nennt in der Fehlermeldung den Grund |
| Nur Doku, nicht geprüft | Actor, UI, Nutzung eines Read Models durch einen Actor |
| Stack | Java + Spring Boot 4, Gradle, jMolecules, Spring Modulith |
| Zuordnung Code ↔ Modell | Annotation bestimmt die Rolle, Name die Identität |
| Emission von Events | Driven Port `DomainEvents` im Application-Ring, eine Überladung `publish(E)` pro Event; der Entscheider gibt das Event zurück, der Application Service sendet es |
| Nachweis „Entscheider → Event“ und „Policy → Command“ | Die Überladung, die der Compiler wählt; ArchUnit liest den Aufruf. Keine Bytecode-Analyse |
| Zustellung | Outbox in derselben Transaktion wie der Zustand (Spring Modulith Event Publication Registry), mindestens einmal |
| Handler | `@DomainEventHandler` (Rolle im Gate) plus `@ApplicationModuleListener` (Zustellung, Wiederholung); nimmt das Event direkt als Parameter |
| Idempotenz | Als Invariante mit Testklasse an jeder Policy und jedem Read Model |
| Event-Metadaten | Keine Hülle. Spike: Eine generische `EventEnvelope<E>` verliert beim Wiederholen aus der Outbox den Typ von `E` (Jackson 3 lehnt polymorphe Typisierung für `Object` ab). Idempotenz beruht auf der Identität im Event (z. B. `NoteId`), nicht auf einer Event-ID |
| Read Models | Eigene Tabelle, Projektion idempotent; Neuaufbau aus dem Zustand der Aggregate, ein Test vergleicht beide Wege |
| Event-Evolution | Nur additiv; Umbenennen oder Brechen nur mit Migration der Outbox im selben Pull Request. Prüfung als eigener Schritt, nicht Teil des Builds |
| Outbox | Vergänglich; `spring.modulith.events.completion-mode=delete` (im Spike bestätigt). Read Models lassen sich nur aus dem Zustand der lebenden Aggregate neu aufbauen; diese Einschränkung ist akzeptiert |
| Boilerplate | Je Event eine Überladung in Port und Adapter: akzeptiert. Zyklen zwischen Policy und Command schließt die Fachlichkeit aus |
| Schutz des Modells | Der Agent ändert Modell und Code frei; der Schutz vor schwachen Invarianten und Tests wird außerhalb dieses Plans gelöst |
| Ringe | Domäne: Modell und Ports; Application: Application Services, Policies; Infrastructure: Adapter, Read Models |
| Ansichten | Soll: Board aus dem YAML. Ist: Struktur aus dem Code. Beide als Mermaid eingecheckt, vom Pre-commit-Hook erzeugt, vom Build geprüft |
| Ort des Gates | Als Tests unter `src/test` in diesem Repo; ein parametrisierter Test prüft jeden Context ohne Änderung. Eine Extraktion in eine Bibliothek oder ein Modul ist nicht geplant: Es gibt keine Notwendigkeit |
| Package und Datei eines Contexts | Unter `de.fourteen` folgt ein Package je Context, benannt nach dem Context in Kleinschreibung (`notizen`), darunter die Ringe. Die Datei heißt `eventstorming/<Context>.yaml`. Das Gate prüft beides. Gate und seine Tests gehören keinem Context und liegen in `de.fourteen.eventstorming` |
| Events anderer Contexts | Ein Context listet sie unter `imports` (Context, Event, Payload); `on` und `from` nennen sie wie eigene Events, `emits` nicht. Importiert, nicht kopiert: Der Handler nimmt den Record des Nachbarn. Das Gate bekommt die Nachbarn als Parameter und vergleicht den Import mit deren Modell und Code; den Nachbarn selbst prüft dessen eigenes Gate |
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
      - id: nur entwurf einreichbar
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
      - id: doppelte zustellung aendert nichts
        rule: Zweimal zugestellt, löst die Policy das Command nur einmal aus.
        test: Eingereichte_Anträge_prüfen_Test

readModels:
  - name: Offene Anträge
    from: [Antrag eingereicht]
    usedBy: [Sachbearbeiter] # nur Doku
    invariants:
      - id: doppelte zustellung aendert nichts
        rule: Zweimal zugestellt, ändert die Projektion den Zustand nicht.
        test: Offene_Anträge_Idempotenz_Test
      - id: neuaufbau gleich projektion
        rule: Der Neuaufbau aus den Aggregaten ergibt denselben Zustand wie die Projektion der Events.
        test: Offene_Anträge_Neuaufbau_Test
```

Das JSON Schema legt fest:

- Pflichtfelder und erlaubte Werte je Elementtyp,
- eindeutige Namen über alle Elementtypen eines Contexts,
- erlaubte Zeichen in Namen (Buchstaben einschließlich Umlauten, Ziffern, Leerzeichen), damit die Namensregel gültige Java-Bezeichner ergibt,
- höchstens einen Command je Entscheider (`handledBy`),
- mindestens eine Invariante mit Testklasse an jeder Policy und jedem Read Model,
- die ID einer Invariante in kleingeschriebenen Worten mit Leerzeichen, ohne Bindestriche.

Ein Context, der ein Event eines anderen hört, listet es unter `imports`:

```yaml
imports:
  - context: Notizen
    event: Notiz entfernt
    payload:
      - { name: id, type: NotizId }
```

Referenzen zwischen Elementen (`handledBy`, `emits`, `on`, `issues`, `from`) kann JSON Schema nicht auflösen. Die prüft das Gate als ersten Schritt.

## Code-Konventionen

jMolecules-Annotationen tragen die Rolle, der Klassenname trägt die Identität (nach der Namensregel). Die Annotationen sind Behauptungen; das Gate prüft sie gegen die Signaturen im Code.

| Modellelement | Code | Kante belegt durch |
| --- | --- | --- |
| Entscheider (Aggregate) | Domäne: Klasse mit `@AggregateRoot`, ein Feld oder eine Methode mit `@Identity`. Handler-Methode mit `@CommandHandler`, benannt wie der Command; Parameter: erst die Payload des Use Case, dann was der Entscheider braucht (bei einem neuen Aggregate die ID). Rückgabe: seine Events (`E`, `Optional<E>`, `List<E>` oder ein in das Aggregate verschachtelter Record aus Aggregate und Event). Veränderlich: kein Record, Felder können sich ändern | – |
| Entscheider (Service) | Domäne: Klasse mit jMolecules-`@Service`, Repository-Ports per Konstruktor; gibt seine Events zurück. Wiring über eine `@Configuration` in Infrastructure | – |
| Command | Application: öffentliche Methode mit `@CommandHandler` in einer Klasse; Name wie der Command, Parameter sind die Payload; kein Typ, ein `@Command`-Typ ist ein Verstoß | Der Handler des Entscheiders hat denselben Namen und nimmt die Parameter des Use Case zuerst |
| Event | Domäne: Record mit `@DomainEvent` | Der Handler gibt das Event zurück, der Application Service ruft die Überladung `publish(E)` des Ports auf |
| Port `DomainEvents` | Application: Interface mit `@SecondaryPort`, je Event genau eine Methode `publish(E)` | Gate: je Event genau eine Überladung, keine Methode mit Obertyp (`Event`, `Object`) |
| Adapter `DomainEvents` | Infrastructure: Klasse mit `@SecondaryAdapter`; veröffentlicht das Event über `ApplicationEventPublisher` in der laufenden Transaktion | – |
| Application Service (Use Case) | Application: Klasse mit genau einer öffentlichen `@CommandHandler`-Methode; je Command genau eine solche Klasse. Der Methodenname ist der Command, die Parameter sind seine Payload (Name, Typ, `@Nullable` für optionale Felder; die Namen stehen dank `-parameters` im Class-File). Die Methode ruft den Handler des Entscheiders aus `handledBy` auf | Methodenname und Parameter passen zum Command im Modell; Aufruf des Handlers des Entscheiders aus `handledBy` |
| Policy | Application: Klasse; Methode mit `@DomainEventHandler` und `@ApplicationModuleListener`, nimmt das Event direkt | Der Parameter passt zu `on`; Policy ruft die Use-Case-Methode des Commands auf |
| Read Model | Infrastructure: Klasse mit `@QueryModel`, eigene Tabelle; Projektionsmethode mit `@DomainEventHandler` und `@ApplicationModuleListener`; eine Methode für den Neuaufbau | Die Parameter der Projektionsmethoden passen zu `from` |
| Fachlicher Typ | Domäne: Klasse mit `@ValueObject` | Payload-Feld hat diesen Typ |
| Invariante | Testklasse mit dem Namen aus `test` | Klasse existiert |

Regeln für Emission und Zustellung:

1. Events werden nur über den Port `DomainEvents` ausgesendet. `ApplicationEventPublisher` kommt nur im Adapter in Infrastructure vor.
2. Der Port hat je Event genau eine Überladung und keine Methode mit einem Obertyp.
3. Nur Application Services, der Adapter und das Wiring hängen von `DomainEvents` ab; ein Entscheider kennt den Port nicht. Application Services werden nur von Policies und von Eingangsadaptern (z. B. dem Web-Controller) aufgerufen, nicht aus der Domäne.
4. Handler werden nur über den Application Service ihres Commands aufgerufen: ein Application Service je Command (ein Use Case). Er öffnet die Transaktion und kennt sein Command, auch die Stelle der ID. Je nach Entscheider gibt es drei Abläufe:
   - Aggregate, bestehendes: laden (über das Repository des Aggregates), Handler aufrufen, speichern.
   - Aggregate, neues: Handler erzeugt das Aggregate, der Service speichert es.
   - Service: Handler direkt aufrufen. Der Service holt und speichert Aggregate selbst und nur über Repository-Ports; das Gate prüft das.
5. Der Adapter schreibt das Event in derselben Transaktion in die Outbox. Ein Rollback verwirft es mit; zugestellt wird nach dem Commit, mindestens einmal, mit Wiederholung unvollständiger Zustellungen.
6. Jeder Typ im Domänen-Package trägt genau eine jMolecules-Rolle, ausgenommen Exceptions. Im Application-Package ergibt sich die Rolle aus dem Ring (`@ApplicationRing`); dort tragen nur Policies zusätzlich `@DomainEventHandler` an der Methode.
7. Aggregate und Entities sind veränderlich (kein Record, mindestens ein Feld, das sich ändern kann), Value Objects unveränderlich (alle Felder `final`). Ein Aggregate ist seine Identität, ein Value Object sein Wert. Ein ArchUnit-Test prüft beides und begründet es in der Fehlermeldung.
8. Ein Event wird nur additiv geändert: neue Felder sind optional, nichts wird entfernt oder im Typ geändert. Umbenennen oder Brechen geht nur mit einer Migration der Outbox im selben Pull Request.

Zur Namensregel: Payload-Felder heißen im Code wie im Modell. Klassennamen folgen der Regel „Leerzeichen → Unterstrich“.

Zur Nebenläufigkeit: Eine Policy läuft in einer eigenen Transaktion. Ihr Command ist ein neuer Durchlauf durch den Application Service dieses Commands und erzeugt wieder Events in der Outbox. Schlägt er fehl, wiederholt Modulith die Zustellung; deshalb muss jede Policy idempotent sein.

## Prüfungen (Gate)

Das Gate ist ein Testmodul, das in `./gradlew build` läuft und bei jedem Verstoß den Build abbricht. Es baut zwei Graphen, einen aus der YAML-Datei und einen aus dem Code, und vergleicht sie in beide Richtungen.

| Prüfung | Verstoß | Technik |
| --- | --- | --- |
| Schema | Datei verletzt das JSON Schema | JSON-Schema-Validator |
| Referenzen | `handledBy`, `emits`, `on`, `issues`, `from` zeigen ins Leere | Eigener Check im Modellgraphen |
| Datei | Die Datei heißt nicht `<Context>.yaml` | Dateiname gegen `context` |
| Package | Das Base-Package ist nicht `de.fourteen.<context klein>` | Vergleich mit dem Namen des Contexts |
| Imports | Der Nachbar ist nicht gegeben, hat das Event nicht oder mit anderer Payload; sein Record fehlt; der Import wird nicht gehört; der Handler nimmt einen anderen Record als den des Nachbarn; die Domäne hat eine Kopie des Events | Modell und ArchUnit gegen das Modell und den Code des Nachbarn |
| Elemente | Element fehlt im Code oder fehlt im Modell | ArchUnit: Annotationen + Namensregel |
| Rolle | Typ im Domänen-Package ohne jMolecules-Rolle (Exceptions ausgenommen); ein Typ mit `@Command` | ArchUnit |
| Veränderlichkeit | Aggregate oder Entity als Record oder nur mit `final`-Feldern; Value Object mit einem Feld, das sich ändern kann | ArchUnit, mit Begründung in der Meldung |
| jMolecules-Regeln | Verstoß gegen DDD-Regeln (z. B. `@Identity`), die Onion-Ringe oder die Hexagonal-Regeln | `JMoleculesDddRules`, `ensureOnionSimple`, `ensureHexagonal` |
| Command → Entscheider | Handler heißt nicht wie ein Command des Entscheiders, fehlt, oder nimmt die Parameter des Use Case nicht zuerst | ArchUnit: Methodensignatur |
| Command ↔ Application Service | Command im Modell ohne Application Service oder mit mehreren; Application Service ohne Command im Modell; mehr als ein Handler je Klasse; Service ruft den Handler eines anderen Entscheiders als `handledBy` auf, oder gar keinen | ArchUnit: Methode mit `@CommandHandler` und Aufrufe des Handlers |
| Entscheider → Event | Ein Handler gibt ein Event zurück, das nicht in `emits` steht, oder ein Event aus `emits` wird von keinem Handler zurückgegeben; der Application Service sendet ein zurückgegebenes Event nicht | ArchUnit: Rückgabetypen der Handler, Aufrufe der Port-Überladungen |
| Port-Vollständigkeit | Event ohne Überladung, Überladung ohne Event, Methode mit Obertyp | ArchUnit |
| Event → Policy → Command | Der Parameter passt nicht zu `on`, oder die Policy ruft den Use Case eines Commands auf, der nicht in `issues` steht, oder ruft einen in `issues` genannten nie auf | ArchUnit |
| Event → Read Model | Projektionsmethoden passen nicht zu `from` | ArchUnit: Methodensignatur |
| Payload | Name, fachlicher Typ oder `@Nullable` weicht ab: bei Events an den Record-Komponenten, bei Commands an den Parametern des Use Case | Reflection |
| Fachlicher Typ | Typ im Modell ist keine `@ValueObject`-Klasse | ArchUnit |
| Invariante | Testklasse aus `test` existiert nicht (an Entscheider, Policy, Read Model) | Klassensuche im Test-Classpath |
| Abhängigkeiten | `ApplicationEventPublisher` außerhalb des Adapters; `DomainEvents` oder ein Application Service an der falschen Stelle (die Regel erfasst Felder, Konstruktor- und Methodenparameter); Handler-Aufruf am Application Service vorbei; Service greift an einem Repository-Port vorbei auf Aggregate zu | ArchUnit |
| Generierte Dateien | Eingecheckte Ansicht weicht von der Generierung ab | Vergleich nach Generierung |

Die Ausgabe nennt pro Verstoß Modellelement, Code-Element und Richtung, damit der Agent ihn ohne Rückfrage beheben kann.

Die Event-Evolution ist nicht Teil des Gates im Build, weil sie vom Git-Zustand abhängt. Ein eigener Schritt (siehe Umsetzungsschritte) vergleicht die Modell-Datei mit dem Basisbranch: Event umbenannt, entfernt, im Typ geändert oder mit neuem Pflichtfeld, ohne Migration der Outbox im selben Pull Request. In CI holt ein Fetch den Basisbranch, lokal dient `origin/main`.

## Ansichten

Zwei Ansichten, beide als Mermaid-Markdown eingecheckt, damit der Diagramm-Diff im Pull Request steht.

| Ansicht | Quelle | Zeigt | Zielgruppe |
| --- | --- | --- | --- |
| Board (Soll) | YAML | Commands, Events, Entscheider, Policies, Read Models, Invarianten, Payload auf Wunsch | Fachexperten, Reviewer |
| Struktur (Ist) | Kompilierter Code | Aggregate, Value Objects, Repositories, Use Cases, Felder, Operationen, Beziehungen | Reviewer |

Die Struktur-Ansicht gibt es im Repo schon: `docs/domain-model/<Context>.md`, erzeugt von `DomainModelTest` (siehe README). Sie wird nicht im YAML dupliziert.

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

Die Reihenfolge baut erst einen Spike zu den Annahmen, dann eine von Hand geschriebene Referenz und das Gate. Ein früher Pilot prüft Format und Gate an einem realen Context, bevor Evolution, Agent und Board folgen.

1. **Schema und Beispielmodell.** JSON Schema schreiben, ein Context der Notizen-App in YAML: Entscheider `Notiz`, Commands `Notiz erstellen` und `Notiz entfernen`, Events, eine Policy, ein Read Model (z. B. Zähler). Ergebnis: Schema-Validierung läuft im Build.
2. **Modell-Parser.** YAML einlesen, Referenzen auflösen, Namensregel anwenden, Modellgraph aufbauen. Ergebnis: Referenzfehler brechen den Build ab.
3. **Spike zu Envelope und Outbox.** Wegwerf-Spike, verworfen nach dem Ergebnis. Er klärt:
   - Zustellung und Typauflösung eines `@ApplicationModuleListener` mit `EventEnvelope<E>` als Parameter: Erhält ein Listener nur Envelopes seines Typparameters (ggf. mit `ResolvableTypeProvider`)?
   - Serialisierung in `event_publication` und erneute Zustellung: Wird `E` beim Wiederholen korrekt rekonstruiert?
   - Aufbewahrung abgeschlossener Einträge, z. B. über den Completion-Mode von Modulith (löschen statt behalten); die Outbox ist vergänglich.
   - Ob `EventEnvelope` bleibt, und wenn ja, in welchem Package. Mögliche Alternativen: Hülle im Application-Ring (Infrastructure darf ihn importieren, damit entfällt das Package `eventing` außerhalb der Ringe) oder gar keine Hülle, wenn ID und Zeitpunkt anders transportiert werden.

   Ergebnis: Entscheidung über Hülle und Package, die in die Konventionen einfließt.
4. **Referenzimplementierung von Hand.** Das Beispielmodell mit jMolecules umsetzen: Port `DomainEvents` mit Überladungen, Adapter, Outbox über Spring Modulith, Policy, Read Model mit Neuaufbau, ein Application Service je Command (bestehendes und neues Aggregate sowie ein Service als Entscheider), Testklassen für alle Invarianten. Ergebnis: Konventionen sind an echtem Code belegt.
5. **Gate, statischer Teil.** ArchUnit-Regeln für Elemente, Rollen, Signaturen, Überladungen, Payload, fachliche Typen, Invarianten-Testklassen und Abhängigkeiten, dazu die jMolecules-Regeln. Ergebnis: Referenzimplementierung ist grün.
6. **Pilot (erster Durchstich).** Ein realer Bounded Context, vom Workshop über YAML und Code bis zum grünen statischen Gate. Agent-Anbindung, Evolution und Board fehlen noch. Ergebnis: Liste der Lücken in Schema, Konventionen und Gate, die in die folgenden Schritte einfließt.
7. **Event-Evolution (separater Schritt).** Vergleich der Modell-Datei mit dem Basisbranch, außerhalb von `./gradlew build` (eigener Gradle-Task und CI-Schritt). Zu klären: Kennzeichnung optionaler Felder im Format, Erkennung einer Outbox-Migration im selben Pull Request. Ergebnis: Brechende Änderungen eines Events brechen den CI-Schritt ab.
8. **Negativtests für das Gate.** Pro Verstoßart eine absichtlich kaputte Variante von Modell oder Code, als Fixtures im Testcode, in einem eigenen Package außerhalb des Scans der Gate-Regeln (die Regeln nehmen das Basis-Package als Parameter); der Context Leistungsantrag aus dem Modellformat dient als zweites Beispiel. Jede Variante muss den Build abbrechen. Ergebnis: Das Gate erkennt alle Verstoßarten aus dem Abschnitt Ziel.
9. **Agent-Anbindung.** Anweisungen für den Agenten (Konventionen, Namensregel, Gate als Feedback-Schleife); Gate-Ausgabe so formuliert, dass der Agent sie direkt umsetzt. Ergebnis: Der Agent erzeugt das Beispielmodell neu, bis das Gate grün ist.
10. **Board-Generator, Hook und Prüfung der generierten Dateien.** Mermaid-Board aus der YAML-Datei, Pre-commit-Hook für beide Ansichten, Gate-Prüfung, dass die eingecheckten Ansichten der Generierung entsprechen. Ergebnis: Reviewer und Fachexperten lesen das Beispielmodell als Diagramm im Pull Request; veraltete Ansichten brechen den Build ab.

## Offene Punkte und Risiken

Offen:

- [x] Negativtest für die Hexagonal-Regel: `HexagonalRuleTest`; die Regel greift.
- [x] `EventEnvelope<E>`: entfällt (Spike, Schritt 3).
- [x] Aufbewahrung abgeschlossener Einträge: `completion-mode=delete`.
- [x] Gate für jeden Context ohne handgeschriebenen Test: `EventStormingGateTest` ist über `Contexts.names()` parametrisiert, findet Modell und Nachbarn nach der Namensregel und prüft, dass jedes Modell ein Package hat und umgekehrt.
- [x] Extraktion des Gates in eine Bibliothek oder ein Gradle-Modul: entschieden, wird nicht umgesetzt, weil es keine Notwendigkeit gibt. Das Gate bleibt als Tests in diesem Repo; die Schnittstelle `Gate.check(Modell, Basis-Package, …)` steht.
- [x] Events über Contexts hinweg: `imports`, geprüft gegen Modell und Code des Nachbarn (Beispiel `Auszahlung` als Testfixture, `EventStormingGateImportTest`).
- [x] Abhängigkeiten zwischen Contexts: `ModulithTest` (`ApplicationModules.verify()`) prüft Zyklen und den Zugriff auf Interna; ein Context sieht von einem anderen nur das benannte Interface `events`. Eine Liste erlaubter Richtungen gibt es nicht.

Risiken:

- **Konsistenz statt Fachlichkeit.** Der Agent darf Modell und Code ändern. Ein fachlich falsches, aber konsistentes Modell lässt das Gate durch.
- **Bedingte Events.** Die Überladung zeigt, dass ein Event ausgesendet werden kann, nicht unter welcher Bedingung. Das deckt nur die Testklasse der Invariante ab.
- **Test vorhanden heißt nicht Invariante geprüft.** Die Prüfung verlangt nur die Testklasse, nicht ihren Inhalt. Das gilt auch für die Idempotenz.
- **Zwei Wege zum Read Model.** Projektion und Neuaufbau können auseinanderlaufen; nur der Vergleichstest als Invariante fängt das.
- **Neuaufbau nur aus lebenden Aggregaten.** Die Outbox ist vergänglich. Read Models, die von gelöschten Aggregaten oder von Historie abhängen, lassen sich damit nicht neu aufbauen.
- **Mindestens einmal.** Doppelte Zustellung ist möglich, wenn ein Handler erfolgreich war und das Abhaken scheitert. Sicherheit gibt allein die Idempotenz der Handler.
- **Lambdas und Streams.** Ein Aufruf im Lambda zählt für ArchUnit zur umgebenden Klasse und bleibt sichtbar. Wo er steht, und ob er überhaupt erreicht wird, prüft das Gate nicht.

## Stand der Umsetzung

Schritte 1 bis 10 sind umgesetzt, `./gradlew build` ist grün; was offen bleibt, steht in der Lückenliste von Schritt 6. Seit Fassung 7 geändert: Decider-Stil und Port `DomainEvents` im Application-Ring (siehe Handler unten); `OnionArchitectureTest` erlaubt der Infrastructure den Import genau dieses Ports; das Gate hat die Negativtests `a_decider_that_holds_the_port_is_found` und `a_use_case_that_does_not_send_the_returned_event_is_found`. Seit Fassung 6 geändert: Das Package des Notizen-Contexts heißt `de.fourteen.notizen` (vorher `de.fourteen.notes`), das Fixture `antrag` heißt `leistungsantrag`, die Modelldatei `Notizen.yaml` (vorher `notes.yaml`), das Board `docs/eventstorming/Notizen.md` (nach dem Context benannt); `imports` und die Prüfungen Datei, Package und Imports sind neu. Das Beispiel `Auszahlung` (Fixture unter `src/test`, Modell in `src/test/resources/contexts/`) hört `Antrag geprüft` von `Leistungsantrag`; der Nachbar ist ebenfalls ein Fixture. Die Fixtures liegen jetzt in `src/test/resources/contexts/`. Seit Fassung 5 geändert: Das Notizen-Modell und der Code seiner Domäne, Application und Infrastructure sind deutsch (Tabelle unten); Web-Schicht, REST-Pfad `/api/notes` und Tabellennamen bleiben englisch. Seit Fassung 4 geändert: Commands sind Methoden (das Gate kennt keine `@Command`-Typen mehr), Aggregate sind veränderlich (`MutabilityTest`), Invarianten-IDs ohne Bindestriche, `Activity` heißt `Erstellungsprotokoll`. Abweichungen und Befunde:

- **Schema:** Eindeutige Namen über Elementtypen und „ein Command je Entscheider“ kann JSON Schema nicht ausdrücken; beides prüft `ModelReferences`. Neu im Format: `optional: true` an Payload-Feldern (Gate: gleichbedeutend mit `@Nullable`).
- **Handler:** Bei einem neuen Aggregate kommt die ID vom Repository (`nextId()`) als Parameter nach dem Command. Der Handler gibt seine Events zurück (Decider-Stil); Application Services halten `DomainEvents` und senden sie; erlaubt sind auch Adapter und Wiring.
- **Beispiel:** Das Notizen-Modell ist deutsch (`eventstorming/Notizen.yaml`) und hat drei Entscheider (`Notiz` neu, `Notizentfernung` als Service, `Erstellungsprotokoll` als bestehendes Aggregate), weil ein Entscheider genau einen Command behandelt. Das Leistungsantrag-Modell (deutsch, Umlaute) ist das zweite Beispiel im Testcode, das Auszahlung-Modell das dritte (Events über Contexts).
  Umbenennung gegenüber Fassung 5:

  | Element | Fassung 5 | Fassung 6 |
  | --- | --- | --- |
  | Context | `Notes` | `Notizen` |
  | Entscheider | `Note`, `Note removal`, `Creation record` | `Notiz`, `Notizentfernung`, `Erstellungsprotokoll` |
  | Commands | `Create note`, `Delete note`, `Record creation` | `Notiz erstellen`, `Notiz entfernen`, `Erstellung protokollieren` |
  | Events | `Note created`, `Note deleted`, `Creation recorded` | `Notiz erstellt`, `Notiz entfernt`, `Erstellung protokolliert` |
  | Policy, Read Model | `Record created notes`, `Note count` | `Erstellte Notizen protokollieren`, `Notizenzahl` |
  | Fachliche Typen | `NoteText`, `NoteId`, `Occurrences` | `Notiztext`, `NotizId`, `Anzahl` |
  | Payload-Felder | `noteId`, `note`, `total` | `notizId`, `notiz`, `gesamt` |
  | Invarianten-IDs | `text is never blank` | `text ist nie leer` |

- **Umlaute:** Error Prone `UnicodeInCode` lehnt sie ab; die Prüfung ist im Build abgeschaltet. PMD stürzte bis 7.29.0 ab, sobald eine Datei eine Klasse mit Umlaut im Namen nannte ([pmd/pmd#7240](https://github.com/pmd/pmd/issues/7240)); seit 7.30.0 liest es sie, und das Fixture `antrag` wird mitgescannt.
- **Reihenfolge:** Asynchrone Zustellung kann Events vertauschen; die Projektion `Notizenzahl` prüft deshalb die Notiz selbst.
- **Event-Evolution:** `./gradlew eventEvolutionCheck`, in CI nur bei Pull Requests. Eine Migration ist eine neue Datei unter `src/main/resources/outbox-migrations/`.
- **Schritt 6, Pilot Erinnerungen:** Vom Workshop über das Modell (`eventstorming/Erinnerungen.yaml`, es hört `Notiz entfernt` von Notizen) bis zum Code (`de.fourteen.erinnerungen`: Aggregate `Erinnerung`, Service `Erinnerungsverwerfung`, Policy, Read Model `Geplante Erinnerungen`) ist das Gate grün; Board und Domänenmodell sind generiert. Das Fixture für `EventStormingGateImportTest` ist `Auszahlung` unter `de.fourteen.fixture.auszahlung`. Die Lücken stehen in der Liste unten.
- **Schritt 9, Agent-Anbindung:** Ein Agent hat das Modell Erinnerungen allein, nur mit dem Entwurf (damals `eventstorming/entwurf/Erinnerungen.yaml`, jetzt `eventstorming/Erinnerungen.yaml`) und den Anweisungen (`eventstorming/README.md`, `CLAUDE.md`), bis zum grünen Gate umgesetzt.
- **Lückenliste aus Schritt 6** (für die folgenden Schritte):
  - Kopplung im Start: behoben. Der Start ist `de.fourteen.Application` und gehört keinem Context; sie scannt alles unter `de.fourteen` ohne feste Namen. `TestApplication` (lokale Schleife) und `TestcontainersConfiguration` liegen ebenfalls in `de.fourteen`; die Tests beider Contexts nutzen sie. Ein neuer Context ist ohne Änderung am Start Teil des Produkts. Auch die App-weiten Dinge sind aus Notizen heraus: `SecurityConfiguration`, `DatabaseUrlEnvironmentPostProcessor` und `SecretMaskingConverter` liegen direkt in `de.fourteen`; jeder Context hat seine Flyway-Migrationen neben dem Package (`de/fourteen/<context>/migration/V<yyyyMMdd>_<nn>__<name>.sql`), geladen über `spring.flyway.locations` mit Platzhalter; der Schema-Diff (`SchemaDiffTest`) vergleicht das Ergebnis mit `src/test/resources/schema/schema.txt`.
  - Abhängigkeiten zwischen Contexts: Zyklen und Zugriff auf Interna prüft `ModulithTest`; eine Richtungsliste gibt es nicht. Jeder Context hat eigene `NotizId`, `DomainEvents` und `DomainException`.
  - Jeder Context braucht einen handgeschriebenen Gate-Test: behoben, `EventStormingGateTest` läuft für jeden Context (Fassung 9).
  - Akteur und UI des Modells (`Schreiber`, `Notizliste`) sind reine Dokumentation: Für `Erinnerung planen` gibt es weder REST-Endpunkt noch Frontend, und das Gate merkt es nicht.
  - Smell `too-many-parameters` an `Erinnerung_planen` (damals vier Parameter: Payload, Identität, `DomainEvents`; heute zwei, weil der Handler keinen Port mehr bekommt) behoben: Das Wertobjekt `Erinnerungsziel` (`NotizId`, `Zeitpunkt`) ist die Payload des Commands und des Events `Erinnerung geplant`; das Workshopergebnis (`eventstorming/Erinnerungen.yaml`) ist entsprechend geändert. Die Konvention zwingt bei jedem neuen Aggregate zu Payload und Identität als Parametern; ein Command-Objekt wurde erwogen und verworfen, weil das Projekt Command-Typen bewusst abgeschafft hat.
  - `Geplante_Erinnerungen_Test` prüft die Zustellung der Outbox grob: Er wartet auf eine Zeile und holt die ID mit `max(id)`.
  - Erinnerungen gab es zweimal, als Context und als Fixture: behoben, das Fixture für `imports` ist `Auszahlung`, ein Beispiel ohne Bezug zur App, und sein Nachbar ist das Fixture `Leistungsantrag`.
- **Gate für jeden Context:** `EventStormingGateTest` ist ein parametrisierter Test über `Contexts.names()` (jetzt öffentlich). Er sucht `eventstorming/<Context>.yaml` (Groß-/Kleinschreibung egal), importiert Code und Tests von `de.fourteen.<context>` und baut die Nachbarn aus `imports`; ein Import ohne Modell des Nachbarn ist weiter ein Verstoß des Gates. `EventStormingGateErinnerungenTest` entfällt.
- **Architekturchecks für jeden Context:** `OnionArchitectureTest`, `JMoleculesRulesTest`, `MutabilityTest` und `DomainTypesTest` liegen in `de.fourteen.architecture` und laufen für jedes Package unter `de.fourteen` (`Contexts` liest die Ordner von `src/main/java/de/fourteen`); ein neuer Context wird ohne Änderung geprüft. Pre-commit-Hook, typos und cspell folgen derselben Regel. Das ist keine Extraktion in eine Bibliothek: die Checks liegen weiter als Tests in diesem Repo.
- **Decider-Stil, Grenzen:** Das Gate liest Rückgabetypen bis zur Tiefe 3; ein Record zählt nur, wenn er im Entscheider selbst verschachtelt ist. Ob ein Handler das Event unter der richtigen Bedingung zurückgibt, prüft weiter nur die Testklasse der Invariante. Ein Handler, der ein Event zurückgibt, das der Application Service stillschweigend verwirft, fällt auf; eines, das er unter falscher Bedingung sendet, nicht.
- **Nicht erledigt:** Die übrigen Punkte der Lückenliste (siehe Offene Punkte). Die Extraktion des Gates in eine Bibliothek ist gestrichen.
