package de.fourteen.leistungsantrag.domain;

import org.jmolecules.ddd.annotation.Repository;

@Repository
public interface AntragRepository {

    Antrag finde(Antragsnummer nummer);

    void speichere(Antrag antrag);
}
