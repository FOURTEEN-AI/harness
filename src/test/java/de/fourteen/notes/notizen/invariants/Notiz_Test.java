package de.fourteen.notes.notizen.invariants;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.fourteen.notes.notizen.domain.DomainException;
import de.fourteen.notes.notizen.domain.Notiz;
import de.fourteen.notes.notizen.domain.NotizId;
import de.fourteen.notes.notizen.domain.Notiztext;
import de.fourteen.notes.notizen.events.Notiz_erstellt;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Group;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class Notiz_Test {

    @Nested
    class notiz_erstellen {

        @Test
        void the_decision_holds_the_note_and_an_event_that_says_the_same() {
            Notiz.Entscheidung decision =
                    Notiz.Notiz_erstellen(new Notiztext("Milch kaufen"), new NotizId(7));

            assertThat(decision.notiz().id()).isEqualTo(new NotizId(7));
            assertThat(decision.notiz().text()).isEqualTo(new Notiztext("Milch kaufen"));
            assertThat(decision.ereignis()).isEqualTo(new Notiz_erstellt(7, "Milch kaufen"));
        }
    }

    @Nested
    @Group
    class text_ist_nie_leer {

        @Provide
        Arbitrary<String> blanks() {
            return Arbitraries.strings()
                    .withChars(' ', '\t', '\n', '\r', '\u2003')
                    .ofMaxLength(400);
        }

        @Provide
        Arbitrary<String> validTexts() {
            return Arbitraries.strings()
                    .ofMinLength(1)
                    .ofMaxLength(280)
                    .filter(text -> !text.isBlank() && text.indexOf('\u0000') < 0);
        }

        @Provide
        Arbitrary<String> tooLongTexts() {
            return Arbitraries.strings().alpha().ofMinLength(281).ofMaxLength(600);
        }

        @Property
        void every_blank_text_is_rejected(@ForAll("blanks") String text) {
            assertThatThrownBy(() -> new Notiztext(text)).isInstanceOf(DomainException.class);
        }

        @Property
        void every_text_up_to_280_characters_is_kept_as_written(@ForAll("validTexts") String text) {
            assertThat(new Notiztext(text).value()).isEqualTo(text);
        }

        @Property
        void every_text_over_280_characters_is_rejected(@ForAll("tooLongTexts") String text) {
            assertThatThrownBy(() -> new Notiztext(text)).isInstanceOf(DomainException.class);
        }

        @Test
        void a_text_with_a_null_character_is_rejected_because_the_database_cannot_store_it() {
            assertThatThrownBy(() -> new Notiztext("Milch\u0000kaufen"))
                    .isInstanceOfSatisfying(
                            DomainException.class,
                            e -> assertThat(e.kind()).isEqualTo(DomainException.Kind.INVALID));
        }

        @Test
        void a_text_that_starts_with_a_null_character_is_rejected_too() {
            assertThatThrownBy(() -> new Notiztext("\u0000Milch"))
                    .isInstanceOfSatisfying(
                            DomainException.class,
                            e -> assertThat(e.kind()).isEqualTo(DomainException.Kind.INVALID));
        }

        @Test
        void a_blank_text_cannot_be_built() {
            assertThatThrownBy(() -> new Notiztext("")).isInstanceOf(DomainException.class);
            assertThatThrownBy(() -> new Notiztext("  \n\t")).isInstanceOf(DomainException.class);
        }

        @Test
        void a_missing_text_is_as_invalid_as_a_blank_one() {
            assertThatThrownBy(() -> Notiztext.of(null))
                    .isInstanceOfSatisfying(
                            DomainException.class,
                            e -> assertThat(e.kind()).isEqualTo(DomainException.Kind.INVALID));
        }

        @Test
        void the_text_is_kept_as_it_was_written() {
            assertThat(Notiztext.of("  Milch kaufen \n").value()).isEqualTo("  Milch kaufen \n");
        }
    }
}
