package de.fourteen.fixture.leistungsantrag.infrastructure;

import de.fourteen.fixture.leistungsantrag.domain.Antragsnummer;
import de.fourteen.fixture.leistungsantrag.domain.OffeneAnträgeSicht;
import de.fourteen.fixture.leistungsantrag.events.Antrag_eingereicht;
import de.fourteen.fixture.leistungsantrag.events.Antrag_geprüft;
import java.util.List;
import org.jmolecules.architecture.cqrs.QueryModel;
import org.jmolecules.event.annotation.DomainEventHandler;
import org.springframework.modulith.events.ApplicationModuleListener;

@QueryModel
public class Offene_Anträge implements OffeneAnträgeSicht {

    @Override
    public List<Antragsnummer> offene() {
        return List.of();
    }

    @DomainEventHandler
    @ApplicationModuleListener
    public void on(Antrag_eingereicht ereignis) {}

    @DomainEventHandler
    @ApplicationModuleListener
    public void on(Antrag_geprüft ereignis) {}

    public void rebuild() {}
}
