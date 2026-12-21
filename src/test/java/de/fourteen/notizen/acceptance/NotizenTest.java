package de.fourteen.notizen.acceptance;

import com.tngtech.jgiven.annotation.Description;
import com.tngtech.jgiven.annotation.Pending;
import com.tngtech.jgiven.junit5.lang.de.SzenarioTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Acceptance tests of the notes. The description is the scenario title (the report shows it, not
 * the method name).
 */
class NotizenTest extends SzenarioTest<NotizenStufe, NotizenStufe, NotizenStufe> {

    @Test
    @Description("Eine Notiz wird gespeichert")
    void eine_Notiz_speichern() {
        wenn().ich_die_Notiz_$_speichere("Milch kaufen");
        dann().zeigt_die_Liste_die_Notizen_$_in_dieser_Reihenfolge("Milch kaufen")
                .und()
                .die_Notiz_hat_einen_Zeitstempel();
    }

    @Test
    @Description("Die neueste Notiz steht oben")
    void die_neueste_Notiz_steht_oben() {
        angenommen().eine_Notiz_$_existiert("erste");
        wenn().ich_die_Notiz_$_speichere("zweite");
        dann().zeigt_die_Liste_die_Notizen_$_in_dieser_Reihenfolge("zweite", "erste");
    }

    @Test
    @Description("Eine leere Notiz wird abgelehnt")
    void eine_leere_Notiz_wird_abgelehnt() {
        wenn().ich_eine_leere_Notiz_speichere();
        dann().wird_die_Eingabe_abgelehnt().und().die_Liste_ist_leer();
    }

    @Test
    @Description("Eine Notiz wird entfernt")
    void eine_Notiz_loeschen() {
        angenommen().eine_Notiz_$_existiert("Milch kaufen");
        wenn().ich_die_Notiz_$_loesche("Milch kaufen");
        dann().ist_die_Liste_leer();
    }

    @Test
    @Description("Eine unbekannte Notiz kann nicht entfernt werden")
    void eine_unbekannte_Notiz_loeschen() {
        wenn().ich_eine_unbekannte_Notiz_loesche();
        dann().wird_die_Notiz_nicht_gefunden();
    }

    @Test
    @Pending
    @Manuell("Nur das Frontend zeigt das Eingabefeld")
    @Description("Das Eingabefeld ist nach dem Speichern leer")
    void das_Eingabefeld_ist_nach_dem_Speichern_leer() {
        wenn().ich_die_Notiz_$_speichere("Milch kaufen");
        dann().ist_das_Eingabefeld_leer();
    }

    @Test
    @Description("Eine Notiz mit genau 280 Zeichen wird gespeichert")
    void eine_Notiz_mit_genau_280_Zeichen_wird_gespeichert() {
        wenn().ich_eine_Notiz_mit_280_Zeichen_speichere();
        dann().zeigt_die_Liste_die_Notiz();
    }

    @ParameterizedTest
    @ValueSource(ints = {281, 282, 500, 1000, 10000})
    @Description("Eine zu lange Notiz wird abgelehnt")
    void eine_zu_lange_Notiz_wird_abgelehnt(int zeichen) {
        wenn().ich_eine_Notiz_mit_$_Zeichen_speichere(zeichen);
        dann().wird_die_Eingabe_als_zu_lang_abgelehnt().und().die_Liste_ist_leer();
    }

    @Test
    @Description("Eine Notiz, die durch Zeilenumbrüche zu lang wird, wird abgelehnt")
    void eine_Notiz_die_durch_Zeilenumbrueche_zu_lang_wird_wird_abgelehnt() {
        wenn().ich_eine_Notiz_mit_275_Zeichen_und_6_Zeilenumbruechen_speichere();
        dann().wird_die_Eingabe_als_zu_lang_abgelehnt().und().die_Liste_ist_leer();
    }

    @Test
    @Pending
    @Manuell("Nur das Frontend zeigt den Zeichenzähler")
    @Description("Der Zeichenzähler zählt beim Tippen mit")
    void der_Zeichenzaehler_zaehlt_beim_Tippen_mit() {
        wenn().ich_12_Zeichen_in_das_Eingabefeld_tippe();
        dann().steht_unter_dem_Textfeld_$("12/280");
    }

    @Test
    @Pending
    @Manuell("Nur das Frontend zeigt die Fehlermeldung beim Tippen")
    @Description("Über 280 Zeichen zeigt das Formular eine verständliche Meldung")
    void ueber_280_Zeichen_zeigt_das_Formular_eine_verstaendliche_Meldung() {
        wenn().ich_281_Zeichen_in_das_Eingabefeld_tippe();
        dann().steht_unter_dem_Textfeld_$("281/280")
                .und()
                .die_Meldung_sagt_dass_die_Notiz_zu_lang_ist();
    }
}
