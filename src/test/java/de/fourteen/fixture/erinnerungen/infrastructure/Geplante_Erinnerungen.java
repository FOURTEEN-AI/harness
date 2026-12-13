package de.fourteen.fixture.erinnerungen.infrastructure;

import de.fourteen.fixture.erinnerungen.domain.Erinnerung_geplant;
import de.fourteen.fixture.erinnerungen.domain.Erinnerung_verworfen;
import org.jmolecules.architecture.cqrs.QueryModel;
import org.jmolecules.event.annotation.DomainEventHandler;
import org.springframework.modulith.events.ApplicationModuleListener;

@QueryModel
public class Geplante_Erinnerungen {

    @DomainEventHandler
    @ApplicationModuleListener
    public void on(Erinnerung_geplant ereignis) {}

    @DomainEventHandler
    @ApplicationModuleListener
    public void on(Erinnerung_verworfen ereignis) {}

    public void rebuild() {}
}
