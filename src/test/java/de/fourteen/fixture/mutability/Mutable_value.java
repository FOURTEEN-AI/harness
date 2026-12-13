package de.fourteen.fixture.mutability;

import org.jmolecules.ddd.annotation.ValueObject;

@ValueObject
public class Mutable_value {

    private long value;

    public long value() {
        return value;
    }

    public void change(long value) {
        this.value = value;
    }
}
