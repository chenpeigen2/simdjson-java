package org.simdjson.ffm;

import java.nio.charset.StandardCharsets;
import java.util.Objects;

/**
 * Entry point for simdjson's On-Demand API: parses JSON lazily while values
 * are visited, in a single forward pass.
 */
public final class OnDemandParser {

    public OnDemandParser() {
    }

    public OnDemandDocument parse(byte[] json) {
        Objects.requireNonNull(json, "json");
        return parse(json, 0, json.length);
    }

    public OnDemandDocument parse(byte[] json, int offset, int length) {
        return OnDemandDocument.parse(json, offset, length, false, 0);
    }

    public OnDemandDocument parse(String json) {
        Objects.requireNonNull(json, "json");
        return parse(json.getBytes(StandardCharsets.UTF_8));
    }

    /** Parse copying the input buffer into native memory (used for sub-slices/strings). */
    public OnDemandDocument parseCopy(byte[] json) {
        return OnDemandDocument.parse(json, 0, json.length, true, 0);
    }
}
