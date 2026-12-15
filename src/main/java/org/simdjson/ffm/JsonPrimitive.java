package org.simdjson.ffm;

import java.lang.foreign.MemorySegment;
import java.math.BigDecimal;
import java.math.BigInteger;
import org.simdjson.ffm.internal.NativeBridge;

/** JSON primitive: string, number or boolean. */
public final class JsonPrimitive extends JsonElement {

    JsonPrimitive(NativeDocument document, MemorySegment handle, JsonValueType type) {
        super(document, handle, type);
    }

    public boolean isString() {
        return type() == JsonValueType.STRING;
    }

    public boolean isBoolean() {
        return type() == JsonValueType.BOOLEAN;
    }

    public boolean isNumber() {
        JsonValueType type = type();
        return type == JsonValueType.INT64 || type == JsonValueType.UINT64
                || type == JsonValueType.DOUBLE || type == JsonValueType.BIGINT;
    }

    @Override
    public String getAsString() {
        document.ensureOpen();
        return switch (type()) {
            case STRING -> NativeBridge.valString(document.arena(), handle);
            case BOOLEAN -> Boolean.toString(NativeBridge.valBool(document.arena(), handle));
            case INT64 -> Long.toString(NativeBridge.valInt64(document.arena(), handle));
            case UINT64 -> Long.toUnsignedString(NativeBridge.valUint64(document.arena(), handle));
            case DOUBLE -> Double.toString(NativeBridge.valDouble(document.arena(), handle));
            case BIGINT -> NativeBridge.valBigint(document.arena(), handle);
            default -> throw new IllegalStateException("Not a JSON Primitive: " + type());
        };
    }

    @Override
    public boolean getAsBoolean() {
        if (isBoolean()) {
            return NativeBridge.valBool(document.arena(), handle);
        }
        return Boolean.parseBoolean(getAsString());
    }

    @Override
    public Number getAsNumber() {
        document.ensureOpen();
        return switch (type()) {
            case INT64 -> NativeBridge.valInt64(document.arena(), handle);
            case UINT64 -> new BigInteger(Long.toUnsignedString(NativeBridge.valUint64(document.arena(), handle)));
            case DOUBLE -> NativeBridge.valDouble(document.arena(), handle);
            case BIGINT -> new BigInteger(NativeBridge.valBigint(document.arena(), handle));
            default -> throw new NumberFormatException("Not a number: " + type());
        };
    }

    @Override
    public int getAsInt() {
        if (isNumber()) {
            return getAsNumber().intValue();
        }
        return Integer.parseInt(getAsString());
    }

    @Override
    public long getAsLong() {
        if (isNumber()) {
            return getAsNumber().longValue();
        }
        return Long.parseLong(getAsString());
    }

    @Override
    public float getAsFloat() {
        if (isNumber()) {
            return getAsNumber().floatValue();
        }
        return Float.parseFloat(getAsString());
    }

    @Override
    public double getAsDouble() {
        if (isNumber()) {
            return getAsNumber().doubleValue();
        }
        return Double.parseDouble(getAsString());
    }

    @Override
    public byte getAsByte() {
        if (isNumber()) {
            return getAsNumber().byteValue();
        }
        return Byte.parseByte(getAsString());
    }

    @Override
    public short getAsShort() {
        if (isNumber()) {
            return getAsNumber().shortValue();
        }
        return Short.parseShort(getAsString());
    }

    @Override
    public BigDecimal getAsBigDecimal() {
        if (isNumber()) {
            return new BigDecimal(getAsString());
        }
        return new BigDecimal(getAsString());
    }

    @Override
    public BigInteger getAsBigInteger() {
        if (isNumber()) {
            return getAsNumber() instanceof BigInteger value ? value : new BigInteger(getAsString());
        }
        return new BigInteger(getAsString());
    }
}
