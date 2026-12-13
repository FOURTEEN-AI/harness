package de.fourteen.notizen.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.jgiven.Stage;
import com.tngtech.jgiven.annotation.As;
import com.tngtech.jgiven.annotation.Pending;
import com.tngtech.jgiven.annotation.ProvidedScenarioState;
import com.tngtech.jgiven.annotation.ScenarioState;
import de.fourteen.notizen.application.DomainEvents;
import de.fourteen.notizen.application.NotizEntfernen;
import de.fourteen.notizen.application.NotizErstellen;
import de.fourteen.notizen.application.NotizenAuflisten;
import de.fourteen.notizen.domain.DomainException;
import de.fourteen.notizen.domain.Notiz;
import de.fourteen.notizen.domain.NotizId;
import de.fourteen.notizen.domain.Notizentfernung;
import de.fourteen.notizen.domain.Notiztext;
import de.fourteen.notizen.invariants.DomainEventsFake;
import java.util.List;

/**
 * Steps of the notes scenarios. The When steps call the application service; the repository is an
 * in-memory fake. Methods are named in German like the scenarios.
 */
public class NotizenStage extends Stage<NotizenStage> {

    private final InMemoryNotizRepository repository = new InMemoryNotizRepository();

    private final DomainEvents events = new DomainEventsFake();

    @ProvidedScenarioState private final NotizenAuflisten liste = new NotizenAuflisten(repository);

    private final NotizErstellen anlegen = new NotizErstellen(repository, events);
    private final NotizEntfernen loeschen =
            new NotizEntfernen(new Notizentfernung(repository), events);

    @ScenarioState private Notiz zuletztGespeichert;
    @ScenarioState private DomainException fehler;

    public NotizenStage eine_Notiz_$_existiert(String text) {
        anlegen.Notiz_erstellen(Notiztext.of(text));
        return self();
    }

    public NotizenStage ich_speichere_die_Notiz_$(String text) {
        zuletztGespeichert = anlegen.Notiz_erstellen(Notiztext.of(text));
        return self();
    }

    public NotizenStage ich_speichere_eine_leere_Notiz() {
        try {
            anlegen.Notiz_erstellen(Notiztext.of("  "));
        } catch (DomainException e) {
            fehler = e;
        }
        return self();
    }

    public NotizenStage ich_loesche_die_Notiz_$(String text) {
        NotizId id =
                liste.all().stream()
                        .filter(note -> note.text().value().equals(text))
                        .findFirst()
                        .orElseThrow()
                        .id();
        loeschen.Notiz_entfernen(id);
        return self();
    }

    public NotizenStage ich_loesche_eine_unbekannte_Notiz() {
        try {
            loeschen.Notiz_entfernen(new NotizId(4711));
        } catch (DomainException e) {
            fehler = e;
        }
        return self();
    }

    public NotizenStage die_Liste_zeigt_die_Notizen_$_in_dieser_Reihenfolge(String... texte) {
        assertThat(liste.all().stream().map(note -> note.text().value()).toList())
                .isEqualTo(List.of(texte));
        return self();
    }

    public NotizenStage die_Liste_ist_leer() {
        assertThat(liste.all()).isEmpty();
        return self();
    }

    @As("die Notiz hat einen Zeitstempel")
    public NotizenStage die_Notiz_hat_einen_Zeitstempel() {
        assertThat(zuletztGespeichert.erstelltAm()).isNotNull();
        return self();
    }

    public NotizenStage die_Eingabe_wird_abgelehnt() {
        assertThat(fehler).isNotNull();
        assertThat(fehler.kind()).isEqualTo(DomainException.Kind.INVALID);
        return self();
    }

    public NotizenStage die_Notiz_wird_nicht_gefunden() {
        assertThat(fehler).isNotNull();
        assertThat(fehler.kind()).isEqualTo(DomainException.Kind.NOT_FOUND);
        return self();
    }

    @Pending
    public NotizenStage das_Eingabefeld_ist_leer() {
        return self();
    }

    public NotizenStage ich_eine_Notiz_mit_280_Zeichen_speichere() {
        return ich_eine_Notiz_mit_$_Zeichen_speichere(280);
    }

    public NotizenStage ich_eine_Notiz_mit_$_Zeichen_speichere(int zeichen) {
        return speichere("a".repeat(zeichen));
    }

    @As("ich eine Notiz mit 275 Zeichen und 6 Zeilenumbrüchen speichere")
    public NotizenStage ich_eine_Notiz_mit_275_Zeichen_und_6_Zeilenumbruechen_speichere() {
        return speichere("a".repeat(275) + "\n".repeat(6));
    }

    private NotizenStage speichere(String text) {
        try {
            zuletztGespeichert = anlegen.Notiz_erstellen(Notiztext.of(text));
        } catch (DomainException e) {
            fehler = e;
        }
        return self();
    }

    public NotizenStage zeigt_die_Liste_die_Notiz() {
        assertThat(liste.all()).extracting(Notiz::id).contains(zuletztGespeichert.id());
        return self();
    }

    public NotizenStage wird_die_Eingabe_als_zu_lang_abgelehnt() {
        assertThat(fehler).isNotNull();
        assertThat(fehler.kind()).isEqualTo(DomainException.Kind.INVALID);
        assertThat(fehler.getMessage()).contains("zu lang");
        return self();
    }

    @Pending
    public NotizenStage ich_12_Zeichen_in_das_Eingabefeld_tippe() {
        return self();
    }

    @Pending
    public NotizenStage ich_281_Zeichen_in_das_Eingabefeld_tippe() {
        return self();
    }

    @Pending
    public NotizenStage steht_unter_dem_Textfeld_$(String text) {
        return self();
    }

    @Pending
    @As("die Meldung sagt, dass die Notiz zu lang ist")
    public NotizenStage die_Meldung_sagt_dass_die_Notiz_zu_lang_ist() {
        return self();
    }
}
