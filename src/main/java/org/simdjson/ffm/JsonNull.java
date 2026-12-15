package org.simdjson.ffm;

import java.lang.foreign.MemorySegment;
import java.math.BigDecimal;
import java.math.BigInteger;

/** JSON {@code null} value. */
public final class JsonNull extends JsonElement {

    JsonNull(NativeDocument document, MemorySegment handle, JsonValueType type) {
        super(document, handle, type);
    }

    @Override
    public boolean isJsonNull() {
        return true;
    }

    @Override
    public boolean isJsonPrimitive() {
        return false;
    }

    @Override
    public String getAsString() {
        throw new UnsupportedOperationException("JsonNull cannot be converted to String");
    }

    @Override
    public boolean getAsBoolean() {
        throw new UnsupportedOperationException("JsonNull cannot be converted to Boolean");
    }

    @Override
    public Number getAsNumber() {
        throw new UnsupportedOperationException("JsonNull cannot be converted to Number");
    }

    @Override
    public int getAsInt() {
        throw new UnsupportedOperationException("JsonNull cannot be converted to int");
    }

    @Override
    public long getAsLong() {
        throw new UnsupportedOperationException("JsonNull cannot be converted to long");
    }

    @Override
    public float getAsFloat() {
        throw new UnsupportedOperationException("JsonNull cannot be converted to float");
    }

    @Override
    public double getAsDouble() {
        throw new UnsupportedOperationException("JsonNull cannot be converted to double");
    }

    @Override
    public BigDecimal getAsBigDecimal() {
        throw new UnsupportedOperationException("JsonNull cannot be converted to BigDecimal");
    }

    @Override
    public BigInteger getAsBigInteger() {
        throw new UnsupportedOperationException("JsonNull cannot be converted to BigInteger");
    }

    @Override
    public short getAsShort() {
        throw new UnsupportedOperationException("JsonNull cannot be converted to short");
    }

    @Override
    public byte getAsByte() {
        throw new UnsupportedOperationException("JsonNull cannot be converted to byte");
    }
}
