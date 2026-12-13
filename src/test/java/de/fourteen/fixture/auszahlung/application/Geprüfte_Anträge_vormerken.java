package de.fourteen.fixture.auszahlung.application;

import de.fourteen.fixture.auszahlung.domain.Antragsnummer;
import de.fourteen.fixture.leistungsantrag.domain.Antrag_geprüft;
import org.jmolecules.event.annotation.DomainEventHandler;
import org.springframework.modulith.events.ApplicationModuleListener;

/** Listens to the event of the context Leistungsantrag: the record is theirs, not a copy. */
public class Geprüfte_Anträge_vormerken {

    private final ZahlungVormerken vormerken;

    public Geprüfte_Anträge_vormerken(ZahlungVormerken vormerken) {
        this.vormerken = vormerken;
    }

    @DomainEventHandler
    @ApplicationModuleListener
    public void on(Antrag_geprüft ereignis) {
        vormerken.Zahlung_vormerken(new Antragsnummer(ereignis.antragsnummer().wert()));
    }
}
