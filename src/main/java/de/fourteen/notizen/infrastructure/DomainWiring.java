package de.fourteen.notizen.infrastructure;

import de.fourteen.notizen.domain.NotizRepository;
import de.fourteen.notizen.domain.Notizentfernung;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Die Domäne kennt kein Spring: Ihre Services werden hier verdrahtet. */
@Configuration(proxyBeanMethods = false)
class DomainWiring {

    @Bean
    Notizentfernung notizentfernung(NotizRepository notizen) {
        return new Notizentfernung(notizen);
    }
}
