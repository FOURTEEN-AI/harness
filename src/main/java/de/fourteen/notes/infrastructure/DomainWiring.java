package de.fourteen.notes.infrastructure;

import de.fourteen.notes.domain.DomainEvents;
import de.fourteen.notes.domain.NoteRepository;
import de.fourteen.notes.domain.Note_removal;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The domain knows no Spring: its services are wired here. */
@Configuration(proxyBeanMethods = false)
class DomainWiring {

    @Bean
    Note_removal noteRemoval(NoteRepository notes, DomainEvents events) {
        return new Note_removal(notes, events);
    }
}
