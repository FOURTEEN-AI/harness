package de.fourteen.fixture.leistungsantrag.domain.broken.portindomain;

import de.fourteen.fixture.leistungsantrag.application.DomainEvents;
import org.jmolecules.ddd.annotation.Service;

/** A service of the domain that holds the port: a decider returns its events, it sends none. */
@Service
public class Lauscher {

    private final DomainEvents ereignisse;

    public Lauscher(DomainEvents ereignisse) {
        this.ereignisse = ereignisse;
    }
}
