package org.simdjson.ffm;

import java.lang.foreign.MemorySegment;
import java.math.BigDecimal;
import java.math.BigInteger;

/**
 * JSON {@code null} value. All typed conversions throw
 * {@link UnsupportedOperationException}, matching Gson's {@code JsonNull}.
 */
public final class JsonNull extends JsonElement {

    JsonNull(NativeDocument document, MemorySegment handle, JsonValueType type) {
        super(document, handle, type);
    }

    /**
     * Always returns {@code true}.
     */
    @Override
    public boolean isJsonNull() {
        return true;
    }

    /**
     * Always returns {@code false}: JSON null is not a primitive.
     */
    @Override
    public boolean isJsonPrimitive() {
        return false;
    }

    /**
     * @throws UnsupportedOperationException always
     */
    @Override
    public String getAsString() {
        throw new UnsupportedOperationException("JsonNull cannot be converted to String");
    }

    /**
     * @throws UnsupportedOperationException always
     */
    @Override
    public boolean getAsBoolean() {
        throw new UnsupportedOperationException("JsonNull cannot be converted to Boolean");
    }

    /**
     * @throws UnsupportedOperationException always
     */
    @Override
    public Number getAsNumber() {
        throw new UnsupportedOperationException("JsonNull cannot be converted to Number");
    }

    /**
     * @throws UnsupportedOperationException always
     */
    @Override
    public int getAsInt() {
        throw new UnsupportedOperationException("JsonNull cannot be converted to int");
    }

    /**
     * @throws UnsupportedOperationException always
     */
    @Override
    public long getAsLong() {
        throw new UnsupportedOperationException("JsonNull cannot be converted to long");
    }

    /**
     * @throws UnsupportedOperationException always
     */
    @Override
    public float getAsFloat() {
        throw new UnsupportedOperationException("JsonNull cannot be converted to float");
    }

    /**
     * @throws UnsupportedOperationException always
     */
    @Override
    public double getAsDouble() {
        throw new UnsupportedOperationException("JsonNull cannot be converted to double");
    }

    /**
     * @throws UnsupportedOperationException always
     */
    @Override
    public BigDecimal getAsBigDecimal() {
        throw new UnsupportedOperationException("JsonNull cannot be converted to BigDecimal");
    }

    /**
     * @throws UnsupportedOperationException always
     */
    @Override
    public BigInteger getAsBigInteger() {
        throw new UnsupportedOperationException("JsonNull cannot be converted to BigInteger");
    }

    /**
     * @throws UnsupportedOperationException always
     */
    @Override
    public short getAsShort() {
        throw new UnsupportedOperationException("JsonNull cannot be converted to short");
    }

    /**
     * @throws UnsupportedOperationException always
     */
    @Override
    public byte getAsByte() {
        throw new UnsupportedOperationException("JsonNull cannot be converted to byte");
    }
}
