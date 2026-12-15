package de.fourteen.fixture.leistungsantrag.application;

import de.fourteen.fixture.leistungsantrag.domain.Antragsnummer;
import de.fourteen.fixture.leistungsantrag.domain.OffeneAnträgeSicht;
import java.util.List;

public class OffeneAnträgeAuflisten {

    private final OffeneAnträgeSicht sicht;

    public OffeneAnträgeAuflisten(OffeneAnträgeSicht sicht) {
        this.sicht = sicht;
    }

    public List<Antragsnummer> alle() {
        return sicht.offene();
    }
}
