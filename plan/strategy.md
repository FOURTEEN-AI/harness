# Strategie: Harness als Blueprint und Plattform

Stand: 2026-12-19. Ergebnis eines Interviews. Offene Punkte stehen am Ende.

## Ziel

Einnahmen und Reichweite. Der freie Blueprint schafft Reichweite. Das bezahlte Portal bringt die Einnahmen.
Meilenstein: der erste zahlende Kunde.

## Kunden

- **Direkt:** Businesses und Startups ohne eigene IT. Sie kaufen ein Ergebnis, kein Werkzeug.
- **Consulting:** größere Unternehmen. Das ist eine getrennte Linie mit eigener Marge. Die Plattform ist dafür nur ein Werkzeug.

## Aufteilung des Harness

| Teil | Inhalt | Lizenz und Preis |
|------|--------|------------------|
| Blueprint | Spring Boot, React, Fly.io, Standard-Checks, Coverage Wheel | frei, MIT oder Apache, zum Kopieren |
| Portal | EventStorming-Gate, Domain-Modell-Generator, agentischer Workflow | bezahlt, läuft nur bei uns |

Regeln:

- Standard-Checks sind immer frei.
- Alles, was wir betreiben, kostet. Eigene Gates kosten grundsätzlich.
- Die eigenen Gates sind nur gemeinsam erhältlich, weil sie zusammen am besten wirken. Es gibt keine Abrechnung pro Gate.
- Das Coverage Wheel bleibt frei und ist Reichweite. Es ist eine Adaption der Idee, ohne übernommenen fremden Code oder Text. Ein Quellenhinweis für das Konzept fehlt noch.
- Der Blueprint ist an einen Stack gebunden: ein Stack, dafür tief.

## Differenzierung

Das Gesamtpaket aus Blueprint, Gates und agentischen Workflows. Einzelne Gates gibt es bei anderen Anbietern (GitHub Advanced Security, Sonar, Snyk). Das Zusammenspiel mit dem Workflow gibt es dort nicht.

## Geschäftsmodell

- Walking Skeleton und MVP sind gratis. Der Kunde zahlt nur seine Token. Wir definieren den MVP.
- Danach zahlt der Kunde monatlich für den Zugang zu Gates und Workflows, in drei Stufen nach dem Bestand an Features. Gemessen wird am Monatsende. Dazu kommen die Token.
- Ein Feature ist ein vom agentischen Workflow gebautes Feature. Der Workflow schneidet die Features selbst, der Kunde kann die Zählung nicht beeinflussen.
- Bei Kündigung laufen Gates und Workflow bis zum Stichtag. Danach bleiben Repo und freier Blueprint.
- Der Code gehört dem Kunden.

## Schutz vor Nachbau

Durch Betrieb. Workflow und eigene Gates laufen nur im Portal und werden nie ausgeliefert. Der Blueprint ruft sie auf.

## Reihenfolge

1. Harness fertig bauen.
2. Agentischen Workflow und Portal-Kern als Prototyp bauen. Der Prototyp entscheidet, wo der Workflow endgültig läuft (Tendenz: im Portal).
3. Blueprint vom Portal-Teil trennen und veröffentlichen.
4. Werben.
5. Erster zahlender Kunde. Er kommt über die Reichweite des Blueprints.
6. Weitere Gates nacheinander im Portal.

Die Aufteilung des Repos fällt in Schritt 3. Sie muss vor der Veröffentlichung stehen.

## Risiken

- Der Gratis-MVP ist nur dann ein Gewinn, wenn danach genug Kunden zahlen.
- Ohne Prototyp sind Kosten pro Feature unbekannt. Preise und Stufen lassen sich erst danach setzen.
- Startups ohne IT geben Repo-Zugriff an einen Dritten. Ohne Sicherheitskonzept bricht das Vertrauen.
- Die Standard-Checks sind frei kopierbar. Die Differenzierung liegt allein im Portal.

## Offen

- Verbindliche MVP-Definition (Feature-Zahl).
- Grenzen und Preise der drei Stufen.
- Technische Anbindung des Blueprints ans Portal.
- Sicherheitskonzept für Kundencode (Rechte, Isolierung).
- Betriebskosten im Gratis-Teil (Rechenzeit, Hosting).
- Zeitpunkt der Repo-Aufteilung.
- Quellenhinweis für das Wheel-Konzept.
