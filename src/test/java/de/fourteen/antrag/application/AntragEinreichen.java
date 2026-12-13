package de.fourteen.antrag.application;

import de.fourteen.antrag.domain.Antrag;
import de.fourteen.antrag.domain.AntragRepository;
import de.fourteen.antrag.domain.Antragsnummer;
import de.fourteen.antrag.domain.DomainEvents;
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
