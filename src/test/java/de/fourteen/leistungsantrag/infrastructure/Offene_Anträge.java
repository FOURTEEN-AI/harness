package de.fourteen.leistungsantrag.infrastructure;

import de.fourteen.leistungsantrag.domain.Antrag_eingereicht;
import de.fourteen.leistungsantrag.domain.Antrag_geprüft;
import org.jmolecules.architecture.cqrs.QueryModel;
import org.jmolecules.event.annotation.DomainEventHandler;
import org.springframework.modulith.events.ApplicationModuleListener;

@QueryModel
public class Offene_Anträge {

    @DomainEventHandler
    @ApplicationModuleListener
    public void on(Antrag_eingereicht ereignis) {}

    @DomainEventHandler
    @ApplicationModuleListener
    public void on(Antrag_geprüft ereignis) {}

    public void rebuild() {}
}
