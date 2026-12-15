package org.simdjson.ffm;

import java.nio.charset.StandardCharsets;
import java.util.Objects;

/**
 * Entry point for simdjson's On-Demand API: parses JSON lazily while values
 * are visited, in a single forward pass.
 *
 * <p>Example:
 * <pre>{@code
 * try (OnDemandDocument doc = new OnDemandParser().parse(json)) {
 *     long id = doc.root().getAsObject().get("id").getAsLong();
 * }
 * }</pre>
 */
public final class OnDemandParser {

    /** Creates a stateless On-Demand parser. */
    public OnDemandParser() {
    }

    /**
     * Parses a UTF-8 JSON document.
     *
     * @throws JsonSyntaxException if the JSON is invalid
     */
    public OnDemandDocument parse(byte[] json) {
        Objects.requireNonNull(json, "json");
        return parse(json, 0, json.length);
    }

    /**
     * Parses a contiguous slice of a UTF-8 JSON document.
     *
     * @param json backing bytes
     * @param offset start offset
     * @param length number of JSON bytes
     * @throws JsonSyntaxException if the JSON is invalid
     */
    public OnDemandDocument parse(byte[] json, int offset, int length) {
        return OnDemandDocument.parse(json, offset, length, false, 0);
    }

    /**
     * Parses a JSON string.
     *
     * @throws JsonSyntaxException if the JSON is invalid
     */
    public OnDemandDocument parse(String json) {
        Objects.requireNonNull(json, "json");
        return parse(json.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Parses a JSON document by copying the input into native padded memory
     * (frees the caller's buffer for reuse immediately).
     *
     * @throws JsonSyntaxException if the JSON is invalid
     */
    public OnDemandDocument parseCopy(byte[] json) {
        return OnDemandDocument.parse(json, 0, json.length, true, 0);
    }
}
