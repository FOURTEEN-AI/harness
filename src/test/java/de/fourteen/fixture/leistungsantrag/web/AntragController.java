package de.fourteen.fixture.leistungsantrag.web;

import de.fourteen.fixture.leistungsantrag.application.AntragEinreichen;
import de.fourteen.fixture.leistungsantrag.application.OffeneAnträgeAuflisten;
import de.fourteen.fixture.leistungsantrag.domain.Antragsnummer;
import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// A fixture for the gate, not part of the app: no profile "fixture" is ever active, so the scan
// of the app skips it.
@Profile("fixture")
@RestController
@RequestMapping("/api/claims")
class AntragController {

    private final AntragEinreichen einreichen;
    private final OffeneAnträgeAuflisten auflisten;

    AntragController(AntragEinreichen einreichen, OffeneAnträgeAuflisten auflisten) {
        this.einreichen = einreichen;
        this.auflisten = auflisten;
    }

    @GetMapping("/open")
    List<Long> open() {
        return auflisten.alle().stream().map(Antragsnummer::wert).toList();
    }

    @PostMapping("/{number}/submission")
    void submit(@PathVariable long number) {
        einreichen.Antrag_einreichen(new Antragsnummer(number));
    }
}
