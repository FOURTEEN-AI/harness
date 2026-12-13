package de.fourteen.fixture.leistungsantrag.application;

import de.fourteen.fixture.leistungsantrag.domain.Antrag;
import de.fourteen.fixture.leistungsantrag.domain.AntragRepository;
import de.fourteen.fixture.leistungsantrag.domain.Antragsnummer;
import de.fourteen.fixture.leistungsantrag.domain.DomainEvents;
import org.jmolecules.architecture.cqrs.CommandHandler;

public class AntragEinreichen {

    private final AntragRepository anträge;
    private final DomainEvents ereignisse;

    public AntragEinreichen(AntragRepository anträge, DomainEvents ereignisse) {
        this.anträge = anträge;
        this.ereignisse = ereignisse;
    }

    @CommandHandler
    public void Antrag_einreichen(Antragsnummer antragsnummer) {
        Antrag antrag = anträge.finde(antragsnummer);
        anträge.speichere(antrag.Antrag_einreichen(antragsnummer, ereignisse));
    }
}
