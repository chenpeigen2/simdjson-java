package org.simdjson.ffm;

import java.lang.foreign.MemorySegment;
import java.math.BigDecimal;
import java.math.BigInteger;
import org.simdjson.ffm.internal.NativeBridge;

/**
 * JSON primitive: string, number or boolean, with Gson-compatible coercions.
 *
 * <p>Numbers keep simdjson's distinction between signed 64-bit, unsigned
 * 64-bit, double and big integers; strings can be parsed on demand by the
 * numeric coercions.
 */
public final class JsonPrimitive extends JsonElement {

    JsonPrimitive(NativeDocument document, MemorySegment handle, JsonValueType type) {
        super(document, handle, type);
    }

    /**
     * Returns {@code true} if this is a JSON string.
     */
    public boolean isString() {
        return type() == JsonValueType.STRING;
    }

    /**
     * Returns {@code true} if this is a JSON boolean.
     */
    public boolean isBoolean() {
        return type() == JsonValueType.BOOLEAN;
    }

    /**
     * Returns {@code true} if this is a JSON number (any numeric type).
     */
    public boolean isNumber() {
        JsonValueType type = type();
        return type == JsonValueType.INT64 || type == JsonValueType.UINT64
                || type == JsonValueType.DOUBLE || type == JsonValueType.BIGINT;
    }

    /**
     * Returns the string form: the string itself, {@code "true"}/{@code "false"},
     * or the decimal representation of the number.
     */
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

    /**
     * Returns the boolean value; booleans are returned directly and other
     * primitives are parsed via {@link Boolean#parseBoolean(String)}.
     */
    @Override
    public boolean getAsBoolean() {
        if (isBoolean()) {
            return NativeBridge.valBool(document.arena(), handle);
        }
        return Boolean.parseBoolean(getAsString());
    }

    /**
     * Returns the numeric value with a Java number matching the simdjson type
     * ({@link Long}, {@link BigInteger} for unsigned/big integers, or
     * {@link Double}).
     *
     * @throws NumberFormatException if this primitive is not a number
     */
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

    /**
     * Returns the value as an {@code int}.
     *
     * @throws NumberFormatException if the value is not a number or numeric string
     */
    @Override
    public int getAsInt() {
        if (isNumber()) {
            return getAsNumber().intValue();
        }
        return Integer.parseInt(getAsString());
    }

    /**
     * Returns the value as a {@code long}.
     *
     * @throws NumberFormatException if the value is not a number or numeric string
     */
    @Override
    public long getAsLong() {
        if (isNumber()) {
            return getAsNumber().longValue();
        }
        return Long.parseLong(getAsString());
    }

    /**
     * Returns the value as a {@code float}.
     *
     * @throws NumberFormatException if the value is not a number or numeric string
     */
    @Override
    public float getAsFloat() {
        if (isNumber()) {
            return getAsNumber().floatValue();
        }
        return Float.parseFloat(getAsString());
    }

    /**
     * Returns the value as a {@code double}.
     *
     * @throws NumberFormatException if the value is not a number or numeric string
     */
    @Override
    public double getAsDouble() {
        if (isNumber()) {
            return getAsNumber().doubleValue();
        }
        return Double.parseDouble(getAsString());
    }

    /**
     * Returns the value as a {@code byte}.
     *
     * @throws NumberFormatException if the value is not a number or numeric string
     */
    @Override
    public byte getAsByte() {
        if (isNumber()) {
            return getAsNumber().byteValue();
        }
        return Byte.parseByte(getAsString());
    }

    /**
     * Returns the value as a {@code short}.
     *
     * @throws NumberFormatException if the value is not a number or numeric string
     */
    @Override
    public short getAsShort() {
        if (isNumber()) {
            return getAsNumber().shortValue();
        }
        return Short.parseShort(getAsString());
    }

    /**
     * Returns the value as a {@link BigDecimal}.
     *
     * @throws NumberFormatException if the value is not numeric
     */
    @Override
    public BigDecimal getAsBigDecimal() {
        return new BigDecimal(getAsString());
    }

    /**
     * Returns the value as a {@link BigInteger}.
     *
     * @throws NumberFormatException if the value is not an integer
     */
    @Override
    public BigInteger getAsBigInteger() {
        if (isNumber()) {
            return getAsNumber() instanceof BigInteger value ? value : new BigInteger(getAsString());
        }
        return new BigInteger(getAsString());
    }
}
