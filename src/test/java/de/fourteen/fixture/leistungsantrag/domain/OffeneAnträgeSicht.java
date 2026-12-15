package de.fourteen.fixture.leistungsantrag.domain;

import java.util.List;
import org.jmolecules.ddd.annotation.Repository;

@Repository
public interface OffeneAnträgeSicht {

    List<Antragsnummer> offene();
}
