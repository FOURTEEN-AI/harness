package de.fourteen.hexagon;

import de.fourteen.fixture.leistungsantrag.infrastructure.Ereignisse;
import org.jmolecules.architecture.hexagonal.PrimaryAdapter;

/** A primary adapter that reaches into a secondary adapter: the hexagon forbids it. */
@PrimaryAdapter
public class Verbotenes {

    Ereignisse ereignisse;
}
