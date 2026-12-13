package de.fourteen.fixture.auszahlung.domain;

import org.jmolecules.ddd.annotation.Repository;

@Repository
public interface ZahlungRepository {

    ZahlungId nextId();

    void add(Zahlung zahlung);
}
