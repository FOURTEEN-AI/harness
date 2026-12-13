package de.fourteen.fixture.auszahlung.application;

import de.fourteen.fixture.auszahlung.domain.Antragsnummer;
import de.fourteen.fixture.auszahlung.domain.Zahlung;
import de.fourteen.fixture.auszahlung.domain.ZahlungRepository;
import org.jmolecules.architecture.cqrs.CommandHandler;

public class ZahlungVormerken {

    private final ZahlungRepository zahlungen;
    private final DomainEvents ereignisse;

    public ZahlungVormerken(ZahlungRepository zahlungen, DomainEvents ereignisse) {
        this.zahlungen = zahlungen;
        this.ereignisse = ereignisse;
    }

    @CommandHandler
    public void Zahlung_vormerken(Antragsnummer antragsnummer) {
        Zahlung.Entscheidung entscheidung =
                Zahlung.Zahlung_vormerken(antragsnummer, zahlungen.nextId());
        zahlungen.add(entscheidung.zahlung());
        ereignisse.publish(entscheidung.ereignis());
    }
}
