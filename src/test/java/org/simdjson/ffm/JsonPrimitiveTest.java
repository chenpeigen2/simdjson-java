package org.simdjson.ffm;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.math.BigInteger;
import org.junit.jupiter.api.Test;

class JsonPrimitiveTest {

    private static JsonPrimitive primitive(String json) {
        return JsonParser.parseString(json).getAsJsonPrimitive();
    }

    @Test
    void kindChecks() {
        assertTrue(primitive("\"s\"").isString());
        assertFalse(primitive("\"s\"").isNumber());
        assertTrue(primitive("true").isBoolean());
        assertFalse(primitive("true").isNumber());
        assertTrue(primitive("42").isNumber());
        assertTrue(primitive("1.5").isNumber());
        assertTrue(primitive("18446744073709551615").isNumber());
        assertTrue(JsonParser.parseStringStrictNumbers("99999999999999999999999999")
                .getAsJsonPrimitive().isNumber());
    }

    @Test
    void getAsStringAcrossTypes() {
        assertEquals("s", primitive("\"s\"").getAsString());
        assertEquals("true", primitive("true").getAsString());
        assertEquals("false", primitive("false").getAsString());
        assertEquals("-42", primitive("-42").getAsString());
        assertEquals("18446744073709551615", primitive("18446744073709551615").getAsString());
        assertEquals("1.5", primitive("1.5").getAsString());
        assertEquals("99999999999999999999999999",
                JsonParser.parseStringStrictNumbers("99999999999999999999999999")
                        .getAsJsonPrimitive().getAsString());
    }

    @Test
    void getAsBoolean() {
        assertTrue(primitive("true").getAsBoolean());
        assertFalse(primitive("false").getAsBoolean());
        assertTrue(primitive("\"true\"").getAsBoolean());
        assertFalse(primitive("\"anything\"").getAsBoolean());
    }

    @Test
    void getAsNumberMatchesType() {
        assertEquals(42L, primitive("42").getAsNumber());
        assertEquals(new BigInteger("18446744073709551615"),
                primitive("18446744073709551615").getAsNumber());
        assertEquals(1.5, primitive("1.5").getAsNumber());
        assertEquals(new BigInteger("99999999999999999999999999"),
                JsonParser.parseStringStrictNumbers("99999999999999999999999999")
                        .getAsJsonPrimitive().getAsNumber());
        assertThrows(NumberFormatException.class, () -> primitive("\"abc\"").getAsNumber());
        assertThrows(NumberFormatException.class, () -> primitive("true").getAsNumber());
    }

    @Test
    void numericCoercionsFromNumbers() {
        JsonPrimitive intValue = primitive("42");
        assertEquals(42, intValue.getAsInt());
        assertEquals(42L, intValue.getAsLong());
        assertEquals(42f, intValue.getAsFloat());
        assertEquals(42.0, intValue.getAsDouble());
        assertEquals((byte) 42, intValue.getAsByte());
        assertEquals((short) 42, intValue.getAsShort());
        assertEquals(new BigDecimal("42"), intValue.getAsBigDecimal());
        assertEquals(BigInteger.valueOf(42), intValue.getAsBigInteger());

        JsonPrimitive doubleValue = primitive("2.5");
        assertEquals(2, doubleValue.getAsInt());
        assertEquals(2L, doubleValue.getAsLong());
        assertEquals(2.5f, doubleValue.getAsFloat());
        assertEquals(2.5, doubleValue.getAsDouble());
        assertEquals(new BigDecimal("2.5"), doubleValue.getAsBigDecimal());
    }

    @Test
    void numericCoercionsFromStrings() {
        JsonPrimitive stringNumber = primitive("\"42\"");
        assertEquals(42, stringNumber.getAsInt());
        assertEquals(42L, stringNumber.getAsLong());
        assertEquals(42f, stringNumber.getAsFloat());
        assertEquals(42.0, stringNumber.getAsDouble());
        assertEquals((byte) 42, stringNumber.getAsByte());
        assertEquals((short) 42, stringNumber.getAsShort());
        assertEquals(new BigDecimal("42"), stringNumber.getAsBigDecimal());
        assertEquals(BigInteger.valueOf(42), stringNumber.getAsBigInteger());
    }

    @Test
    void unsignedAndBigIntegerCoercions() {
        JsonPrimitive unsigned = primitive("18446744073709551615");
        assertEquals(new BigInteger("18446744073709551615"), unsigned.getAsBigInteger());
        assertEquals(new BigDecimal("18446744073709551615"), unsigned.getAsBigDecimal());
        assertEquals(-1L, unsigned.getAsLong());

        JsonPrimitive big = JsonParser.parseStringStrictNumbers("123456789012345678901234567890")
                .getAsJsonPrimitive();
        assertEquals(new BigInteger("123456789012345678901234567890"), big.getAsBigInteger());
        assertEquals(new BigDecimal("123456789012345678901234567890"), big.getAsBigDecimal());
    }

    @Test
    void invalidStringCoercionsThrowNumberFormatException() {
        JsonPrimitive text = primitive("\"abc\"");
        assertThrows(NumberFormatException.class, text::getAsInt);
        assertThrows(NumberFormatException.class, text::getAsLong);
        assertThrows(NumberFormatException.class, text::getAsFloat);
        assertThrows(NumberFormatException.class, text::getAsDouble);
        assertThrows(NumberFormatException.class, text::getAsByte);
        assertThrows(NumberFormatException.class, text::getAsShort);
        assertThrows(NumberFormatException.class, text::getAsBigDecimal);
        assertThrows(NumberFormatException.class, text::getAsBigInteger);
        assertThrows(NumberFormatException.class, () -> primitive("true").getAsInt());
    }
}
