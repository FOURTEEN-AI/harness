package de.fourteen.notes.infrastructure;

import de.fourteen.notes.domain.DomainEvents;
import de.fourteen.notes.domain.NotizRepository;
import de.fourteen.notes.domain.Notizentfernung;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Die Domäne kennt kein Spring: Ihre Services werden hier verdrahtet. */
@Configuration(proxyBeanMethods = false)
class DomainWiring {

    @Bean
    Notizentfernung notizentfernung(NotizRepository notizen, DomainEvents events) {
        return new Notizentfernung(notizen, events);
    }
}
