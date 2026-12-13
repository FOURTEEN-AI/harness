package de.fourteen.antrag.application;

import de.fourteen.antrag.domain.Antrag;
import de.fourteen.antrag.domain.AntragRepository;
import de.fourteen.antrag.domain.Antrag_einreichen;
import de.fourteen.antrag.domain.DomainEvents;

public class AntragEinreichen {

    private final AntragRepository anträge;
    private final DomainEvents ereignisse;

    public AntragEinreichen(AntragRepository anträge, DomainEvents ereignisse) {
        this.anträge = anträge;
        this.ereignisse = ereignisse;
    }

    public void execute(Antrag_einreichen befehl) {
        Antrag antrag = anträge.finde(befehl.antragsnummer());
        anträge.speichere(antrag.handle(befehl, ereignisse));
    }
}
