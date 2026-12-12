package de.fourteen.notes.domain;

/** A request that cannot be served. The web layer maps the kind to an HTTP status. */
public class DomainException extends RuntimeException {

    public enum Kind {
        INVALID,
        NOT_FOUND
    }

    private final Kind kind;

    /** The message goes to the browser. */
    public DomainException(Kind kind, String message) {
        super(message);
        this.kind = kind;
    }

    public Kind kind() {
        return kind;
    }
}
