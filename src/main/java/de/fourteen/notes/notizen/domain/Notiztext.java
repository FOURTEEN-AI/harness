package de.fourteen.notes.notizen.domain;

import org.jmolecules.ddd.annotation.ValueObject;
import org.jspecify.annotations.Nullable;

/** Was eine Notiz sagt. Nie leer, ohne Nullzeichen; der Text bleibt, wie er geschrieben wurde. */
@ValueObject
public record Notiztext(String value) {

    public Notiztext {
        if (value.isBlank()) {
            throw new DomainException(DomainException.Kind.INVALID, "Text darf nicht leer sein");
        }
        if (value.indexOf('\u0000') >= 0) {
            throw new DomainException(
                    DomainException.Kind.INVALID, "Text darf kein Nullzeichen enthalten");
        }
        if (value.length() > 280) {
            throw new DomainException(
                    DomainException.Kind.INVALID, "Text zu lang (höchstens 280 Zeichen)");
        }
    }

    /** Für Eingaben, die fehlen können: Ein fehlender Text ist so ungültig wie ein leerer. */
    public static Notiztext of(@Nullable String text) {
        if (text == null) {
            throw new DomainException(DomainException.Kind.INVALID, "Text darf nicht leer sein");
        }
        return new Notiztext(text);
    }
}
