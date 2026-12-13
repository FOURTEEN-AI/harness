package de.fourteen.antrag.domain;

import org.jmolecules.architecture.cqrs.CommandHandler;
import org.jmolecules.ddd.annotation.Service;

@Service
public class Prüfung {

    private final AntragRepository anträge;
    private final DomainEvents ereignisse;

    public Prüfung(AntragRepository anträge, DomainEvents ereignisse) {
        this.anträge = anträge;
        this.ereignisse = ereignisse;
    }

    @CommandHandler
    public void handle(Antrag_prüfen befehl) {
        anträge.speichere(anträge.finde(befehl.antragsnummer()));
        ereignisse.publish(new Antrag_geprüft(befehl.antragsnummer()));
    }
}
