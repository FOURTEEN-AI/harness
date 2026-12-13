package de.fourteen.leistungsantrag.application;

import de.fourteen.leistungsantrag.domain.Antrag;
import de.fourteen.leistungsantrag.domain.AntragRepository;
import de.fourteen.leistungsantrag.domain.Antragsnummer;
import de.fourteen.leistungsantrag.domain.DomainEvents;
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
