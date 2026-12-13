package de.fourteen.notizen.infrastructure;

import de.fourteen.notizen.domain.DomainEvents;
import de.fourteen.notizen.domain.NotizRepository;
import de.fourteen.notizen.domain.Notizentfernung;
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
