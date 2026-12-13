package de.fourteen.fixture.auszahlung.application;

import de.fourteen.fixture.auszahlung.domain.Zahlung_vorgemerkt;
import org.jmolecules.architecture.hexagonal.SecondaryPort;

@SecondaryPort
public interface DomainEvents {

    void publish(Zahlung_vorgemerkt event);
}
