package de.fourteen.notes.erinnerungen.infrastructure;

import de.fourteen.notes.erinnerungen.domain.ErinnerungRepository;
import de.fourteen.notes.erinnerungen.domain.Erinnerungsverwerfung;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Die Domäne kennt kein Spring: Ihre Services werden hier verdrahtet. */
@Configuration(proxyBeanMethods = false)
class ErinnerungenWiring {

    @Bean
    Erinnerungsverwerfung erinnerungsverwerfung(ErinnerungRepository erinnerungen) {
        return new Erinnerungsverwerfung(erinnerungen);
    }
}
