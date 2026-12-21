package de.fourteen.notes.notizen.domain;

import org.jmolecules.ddd.annotation.Repository;

/** Die Lesesicht auf die Zahl der Notizen: eine Frage, kein Command. */
@Repository
public interface NotizenzahlSicht {

    Anzahl anzahl();
}
