package de.fourteen.fixture.leistungsantrag.application.broken.nolistener;

import de.fourteen.fixture.leistungsantrag.domain.Antrag_eingereicht;
import org.jmolecules.event.annotation.DomainEventHandler;

/** A handler that the outbox does not deliver to. */
public class Ohne_Zustellung {

    @DomainEventHandler
    public void on(Antrag_eingereicht ereignis) {}
}
