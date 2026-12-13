package de.fourteen.erinnerungen.infrastructure;

import de.fourteen.erinnerungen.domain.DomainEvents;
import de.fourteen.erinnerungen.domain.ErinnerungRepository;
import de.fourteen.erinnerungen.domain.Erinnerungsverwerfung;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Die Domäne kennt kein Spring: Ihre Services werden hier verdrahtet. */
@Configuration(proxyBeanMethods = false)
class ErinnerungenWiring {

    @Bean
    Erinnerungsverwerfung erinnerungsverwerfung(
            ErinnerungRepository erinnerungen, DomainEvents events) {
        return new Erinnerungsverwerfung(erinnerungen, events);
    }
}
