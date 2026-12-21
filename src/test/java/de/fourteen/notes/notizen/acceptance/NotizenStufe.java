package de.fourteen.notes.notizen.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.jgiven.annotation.As;
import com.tngtech.jgiven.annotation.ProvidedScenarioState;
import com.tngtech.jgiven.annotation.ScenarioState;
import com.tngtech.jgiven.lang.de.Stufe;
import de.fourteen.notes.notizen.application.DomainEvents;
import de.fourteen.notes.notizen.application.NotizEntfernen;
import de.fourteen.notes.notizen.application.NotizErstellen;
import de.fourteen.notes.notizen.application.NotizenAuflisten;
import de.fourteen.notes.notizen.domain.DomainException;
import de.fourteen.notes.notizen.domain.Notiz;
import de.fourteen.notes.notizen.domain.NotizId;
import de.fourteen.notes.notizen.domain.Notizentfernung;
import de.fourteen.notes.notizen.domain.Notiztext;
import de.fourteen.notes.notizen.invariants.DomainEventsFake;
import java.util.List;

/**
 * Steps (Stufe) of the notes scenarios. The When steps call the application service; the repository
 * is an in-memory fake. Methods are named in German like the scenarios.
 */
public class NotizenStufe extends Stufe<NotizenStufe> {

    private final InMemoryNotizRepository repository = new InMemoryNotizRepository();

    private final DomainEvents events = new DomainEventsFake();

    @ProvidedScenarioState private final NotizenAuflisten liste = new NotizenAuflisten(repository);

    private final NotizErstellen anlegen = new NotizErstellen(repository, events);
    private final NotizEntfernen loeschen =
            new NotizEntfernen(new Notizentfernung(repository), events);

    @ScenarioState private Notiz zuletztGespeichert;
    @ScenarioState private DomainException fehler;

    public NotizenStufe eine_Notiz_$_existiert(String text) {
        anlegen.Notiz_erstellen(Notiztext.of(text));
        return self();
    }

    public NotizenStufe ich_die_Notiz_$_speichere(String text) {
        zuletztGespeichert = anlegen.Notiz_erstellen(Notiztext.of(text));
        return self();
    }

    public NotizenStufe ich_eine_leere_Notiz_speichere() {
        try {
            anlegen.Notiz_erstellen(Notiztext.of("  "));
        } catch (DomainException e) {
            fehler = e;
        }
        return self();
    }

    public NotizenStufe ich_die_Notiz_$_loesche(String text) {
        NotizId id =
                liste.all().stream()
                        .filter(note -> note.text().value().equals(text))
                        .findFirst()
                        .orElseThrow()
                        .id();
        loeschen.Notiz_entfernen(id);
        return self();
    }

    public NotizenStufe ich_eine_unbekannte_Notiz_loesche() {
        try {
            loeschen.Notiz_entfernen(new NotizId(4711));
        } catch (DomainException e) {
            fehler = e;
        }
        return self();
    }

    public NotizenStufe zeigt_die_Liste_die_Notizen_$_in_dieser_Reihenfolge(String... texte) {
        assertThat(liste.all().stream().map(note -> note.text().value()).toList())
                .isEqualTo(List.of(texte));
        return self();
    }

    public NotizenStufe ist_die_Liste_leer() {
        assertThat(liste.all()).isEmpty();
        return self();
    }

    public NotizenStufe die_Liste_ist_leer() {
        return ist_die_Liste_leer();
    }

    @As("die Notiz hat einen Zeitstempel")
    public NotizenStufe die_Notiz_hat_einen_Zeitstempel() {
        assertThat(zuletztGespeichert.erstelltAm()).isNotNull();
        return self();
    }

    public NotizenStufe wird_die_Eingabe_abgelehnt() {
        assertThat(fehler).isNotNull();
        assertThat(fehler.kind()).isEqualTo(DomainException.Kind.INVALID);
        return self();
    }

    public NotizenStufe wird_die_Notiz_nicht_gefunden() {
        assertThat(fehler).isNotNull();
        assertThat(fehler.kind()).isEqualTo(DomainException.Kind.NOT_FOUND);
        return self();
    }

    public NotizenStufe ich_eine_Notiz_mit_280_Zeichen_speichere() {
        return ich_eine_Notiz_mit_$_Zeichen_speichere(280);
    }

    public NotizenStufe ich_eine_Notiz_mit_$_Zeichen_speichere(int zeichen) {
        return speichere("a".repeat(zeichen));
    }

    @As("ich eine Notiz mit 275 Zeichen und 6 Zeilenumbrüchen speichere")
    public NotizenStufe ich_eine_Notiz_mit_275_Zeichen_und_6_Zeilenumbruechen_speichere() {
        return speichere("a".repeat(275) + "\n".repeat(6));
    }

    private NotizenStufe speichere(String text) {
        try {
            zuletztGespeichert = anlegen.Notiz_erstellen(Notiztext.of(text));
        } catch (DomainException e) {
            fehler = e;
        }
        return self();
    }

    public NotizenStufe zeigt_die_Liste_die_Notiz() {
        assertThat(liste.all()).extracting(Notiz::id).contains(zuletztGespeichert.id());
        return self();
    }

    public NotizenStufe wird_die_Eingabe_als_zu_lang_abgelehnt() {
        assertThat(fehler).isNotNull();
        assertThat(fehler.kind()).isEqualTo(DomainException.Kind.INVALID);
        assertThat(fehler.getMessage()).contains("zu lang");
        return self();
    }
}
