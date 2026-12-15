package org.simdjson.ffm;

/** A key/value field yielded while iterating an {@link OnDemandObject}. */
public final class OnDemandField {

    private final String key;
    private final OnDemandValue value;

    OnDemandField(String key, OnDemandValue value) {
        this.key = key;
        this.value = value;
    }

    /**
     * Field name, unescaped.
     */
    public String getKey() {
        return key;
    }

    /**
     * Field value (single-pass; consume before advancing the iterator).
     */
    public OnDemandValue getValue() {
        return value;
    }
}
