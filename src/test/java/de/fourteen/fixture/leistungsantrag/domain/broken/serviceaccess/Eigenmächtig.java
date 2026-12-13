package de.fourteen.fixture.leistungsantrag.domain.broken.serviceaccess;

import de.fourteen.fixture.leistungsantrag.domain.Antrag;
import de.fourteen.fixture.leistungsantrag.domain.Antragsnummer;
import org.jmolecules.ddd.annotation.Service;

/** A domain service that makes an aggregate, not through a repository port. */
@Service
public class Eigenmächtig {

    public Antrag neu() {
        return new Antrag(new Antragsnummer(1));
    }
}
