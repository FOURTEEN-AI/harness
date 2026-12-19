# Plattform: Zielbeschreibung

Stand: 2026-12-19. Die Strategie steht in [strategy.md](strategy.md).

## Was die Plattform ist

Ein Portal als Web-App. Ein Kunde ohne eigene IT bekommt darin eine Anwendung, die ein agentischer Workflow featureweise baut, unter der Aufsicht der Gates des Harness. Das Portal ist das Produkt und der einzige Verkaufsweg.

## Bestandteile

- **Blueprint:** frei, zum Kopieren. Das Grundgerüst der Anwendung mit Standard-Checks und Coverage Wheel.
- **Gates:** EventStorming-Gate und Domain-Modell-Generator. Sie laufen im Portal. Das CI des Kunden ruft sie auf.
- **Agentischer Workflow:** schneidet die Features und baut sie, jeweils mit einem Pull Request ins Repo des Kunden.
- **Konto und Abrechnung:** Konto, Stufe, Token und Laufzeit.

## Der Weg des Kunden

1. Der Kunde kopiert den Blueprint. Daraus entsteht ein Walking Skeleton.
2. Er verbindet sein Repo mit dem Portal.
3. Der Workflow baut Feature für Feature bis zum MVP. Das ist gratis, der Kunde zahlt nur seine Token.
4. Für weitere Features zahlt der Kunde monatlich, in drei Stufen nach dem Bestand.
5. Bei Kündigung laufen Gates und Workflow bis zum Stichtag. Danach bleiben Repo und freier Blueprint.

## Prinzipien

- Der Code gehört dem Kunden.
- Alles Eigene läuft nur im Portal und wird nie ausgeliefert.
- Die Standard-Checks bleiben frei.
- Die Gates gibt es nur gemeinsam.
- Das Portal zählt die Features, nicht der Kunde.
- Ein Stack, dafür tief.

## Nicht-Ziele

- Kein Marktplatz für Gates Dritter.
- Keine weiteren Stacks, bevor der erste trägt.
- Kein Einzelverkauf von Gates.

## Offen

- Technische Anbindung des Blueprints ans Portal (Aufruf, Schlüssel, Grenze).
- Wo der Workflow endgültig läuft (Tendenz: im Portal, Entscheidung nach dem Prototyp).
- Sicherheitskonzept für Kundencode.
- Definition des MVP und der drei Stufen.
