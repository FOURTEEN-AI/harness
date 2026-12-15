package de.fourteen.notizen.application;

import de.fourteen.notizen.domain.Anzahl;
import de.fourteen.notizen.domain.NotizenzahlSicht;
import org.springframework.stereotype.Service;

/** Wie viele Notizen es gibt. Eine Frage, kein Command: kein Event. */
@Service
public class NotizenZaehlen {

    private final NotizenzahlSicht sicht;

    public NotizenZaehlen(NotizenzahlSicht sicht) {
        this.sicht = sicht;
    }

    public Anzahl anzahl() {
        return sicht.anzahl();
    }
}
