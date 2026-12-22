package de.fourteen.notes.notizen.usecases;

import static org.assertj.core.api.Assertions.assertThat;

import de.fourteen.notes.notizen.application.NotizenZaehlen;
import de.fourteen.notes.notizen.domain.Anzahl;
import org.junit.jupiter.api.Test;

class NotizenZaehlenTest {

    @Test
    void the_count_comes_as_the_view_gives_it() {
        assertThat(new NotizenZaehlen(() -> new Anzahl(3)).anzahl()).isEqualTo(new Anzahl(3));
    }
}
