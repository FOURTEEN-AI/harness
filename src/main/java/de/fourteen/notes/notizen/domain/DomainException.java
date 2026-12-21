package de.fourteen.notes.notizen.domain;

public class DomainException extends RuntimeException {

    public enum Kind {
        INVALID,
        NOT_FOUND
    }

    private final Kind kind;

    public DomainException(Kind kind, String message) {
        super(message);
        this.kind = kind;
    }

    public Kind kind() {
        return kind;
    }
}
