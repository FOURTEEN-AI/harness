package de.fourteen.leistungsantrag.application.broken.seconduse;

import de.fourteen.leistungsantrag.domain.Antragsnummer;
import org.jmolecules.architecture.cqrs.CommandHandler;

/** A second use case for a command that has one. */
public class ZweiterDienst {

    @CommandHandler
    public void Antrag_einreichen(Antragsnummer antragsnummer) {}
}
