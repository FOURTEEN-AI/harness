package de.fourteen.fixture.leistungsantrag.events.broken.domaindep;

import de.fourteen.fixture.leistungsantrag.domain.Antragsnummer;

/** A type of the events ring that holds a type of the domain: other contexts would know it. */
public record Ereignis(Antragsnummer nummer) {}
