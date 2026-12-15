package de.fourteen.fixture.auszahlung.web;

import de.fourteen.fixture.auszahlung.application.ZahlungVormerken;
import de.fourteen.fixture.auszahlung.domain.Antragsnummer;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

// A fixture for the gate, not part of the app: no profile "fixture" is ever active, so the scan
// of the app skips it.
@Profile("fixture")
@RestController
class ZahlungController {

    private final ZahlungVormerken vormerken;

    ZahlungController(ZahlungVormerken vormerken) {
        this.vormerken = vormerken;
    }

    @PostMapping("/api/payments/{number}")
    void reserve(@PathVariable long number) {
        vormerken.Zahlung_vormerken(new Antragsnummer(number));
    }
}
