# language: de
Funktionalität: Notizen im Browser

  @Darstellung
  Szenario: Das Eingabefeld ist nach dem Speichern leer
    Angenommen die Seite der Notizen ist geöffnet
    Wenn ich die Notiz "Milch kaufen" speichere
    Dann ist das Eingabefeld leer

  @Darstellung
  Szenario: Der Zeichenzähler zählt beim Tippen mit
    Angenommen die Seite der Notizen ist geöffnet
    Wenn ich 12 Zeichen in das Eingabefeld tippe
    Dann steht unter dem Textfeld "12/280"

  @Darstellung
  Szenario: Über 280 Zeichen zeigt das Formular eine verständliche Meldung
    Angenommen die Seite der Notizen ist geöffnet
    Wenn ich 281 Zeichen in das Eingabefeld tippe
    Dann steht unter dem Textfeld "281/280"
    Und die Meldung sagt, dass die Notiz zu lang ist
