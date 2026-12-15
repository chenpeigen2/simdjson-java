package org.simdjson.ffm;

/** A key/value field yielded while iterating an {@link OnDemandObject}. */
public final class OnDemandField {

    private final String key;
    private final OnDemandValue value;

    OnDemandField(String key, OnDemandValue value) {
        this.key = key;
        this.value = value;
    }

    public String getKey() {
        return key;
    }

    public OnDemandValue getValue() {
        return value;
    }
}
