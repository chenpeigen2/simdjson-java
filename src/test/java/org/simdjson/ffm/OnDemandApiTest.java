package org.simdjson.ffm;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;
import org.junit.jupiter.api.Test;

class OnDemandApiTest {

    @Test
    void parserParseOverloads() {
        OnDemandParser parser = new OnDemandParser();
        assertNotNull(parser);

        try (OnDemandDocument doc = parser.parse("{\"a\":1}".getBytes(StandardCharsets.UTF_8))) {
            assertEquals(1L, doc.root().getAsObject().get("a").getAsLong());
        }
        try (OnDemandDocument doc = parser.parse("xx[7]yy".getBytes(StandardCharsets.UTF_8), 2, 3)) {
            assertEquals(7L, doc.root().getAsArray().get(0).getAsLong());
        }
        try (OnDemandDocument doc = parser.parse("\"str\"")) {
            assertEquals("str", doc.root().getAsString());
        }
        byte[] copySource = "{\"k\":true}".getBytes(StandardCharsets.UTF_8);
        try (OnDemandDocument doc = parser.parseCopy(copySource)) {
            java.util.Arrays.fill(copySource, (byte) 0);
            assertTrue(doc.root().getAsObject().get("k").getAsBoolean());
        }
        try (OnDemandDocument invalid = parser.parse("{\"a\":")) {
            assertThrows(JsonSyntaxException.class, () -> invalid.root().getAsObject().size());
        }
    }

    @Test
    void documentRootDocumentValueAndClose() {
        try (OnDemandDocument doc = new OnDemandParser().parse("{\"a\":1}")) {
            assertEquals(JsonValueType.OBJECT, doc.root().type());
        }
        try (OnDemandDocument doc = new OnDemandParser().parse("{\"a\":1}")) {
            OnDemandValue value = doc.documentValue();
            assertEquals(JsonValueType.OBJECT, value.type());
            assertEquals(1L, value.getAsObject().get("a").getAsLong());
        }
        try (OnDemandDocument doc = new OnDemandParser().parse("123")) {
            JsonSyntaxException e = assertThrows(JsonSyntaxException.class, doc::documentValue);
            assertEquals(JsonError.SCALAR_DOCUMENT_AS_VALUE, e.error());
        }

        OnDemandDocument doc = new OnDemandParser().parse("{\"a\":1}");
        OnDemandValue root = doc.root();
        doc.close();
        doc.close(); // idempotent
        assertThrows(IllegalStateException.class, root::type);
        assertThrows(IllegalStateException.class, doc::root);
        assertThrows(IllegalStateException.class, doc::documentValue);
    }

    @Test
    void valueScalarAccessors() {
        try (OnDemandDocument doc = new OnDemandParser().parse("{\"s\":\"txt\",\"i\":-12,"
                + "\"u\":18446744073709551615,\"d\":1.5,\"b\":false,\"big\":123456789012345678901234567890}")) {
            OnDemandObject object = doc.root().getAsObject();
            OnDemandValue s = object.get("s");
            assertEquals(JsonValueType.STRING, s.type());
            assertEquals("txt", s.getAsString());
            OnDemandValue i = object.get("i");
            assertEquals(JsonValueType.INT64, i.type());
            assertEquals(-12L, i.getAsLong());
            OnDemandValue u = object.get("u");
            assertEquals(JsonValueType.UINT64, u.type());
            assertEquals(-1L, u.getAsUnsignedLong());
            OnDemandValue d = object.get("d");
            assertEquals(JsonValueType.DOUBLE, d.type());
            assertEquals(1.5, d.getAsDouble());
            OnDemandValue b = object.get("b");
            assertEquals(JsonValueType.BOOLEAN, b.type());
            assertFalse(b.getAsBoolean());
            OnDemandValue big = object.get("big");
            assertEquals(JsonValueType.BIGINT, big.type());
            assertEquals("123456789012345678901234567890", big.getAsBigInteger());
        }
        try (OnDemandDocument doc = new OnDemandParser().parse("{\"u\":18446744073709551615}")) {
            assertEquals("18446744073709551615",
                    Long.toUnsignedString(doc.root().getAsObject().get("u").getAsUnsignedLong()));
        }
    }

    @Test
    void valueNullCheckAndRawJson() {
        try (OnDemandDocument doc = new OnDemandParser().parse("null")) {
            OnDemandValue root = doc.root();
            assertEquals(JsonValueType.NULL, root.type());
            assertTrue(root.isNull());
        }
        try (OnDemandDocument doc = new OnDemandParser().parse("\"x\"")) {
            assertFalse(doc.root().isNull());
        }
        try (OnDemandDocument doc = new OnDemandParser().parse("  123  ")) {
            OnDemandValue root = doc.root();
            assertEquals("123", root.rawJson());
        }
        try (OnDemandDocument doc = new OnDemandParser().parse("[1, 2]")) {
            assertEquals("[1, 2]", doc.root().rawJson());
        }
        try (OnDemandDocument doc = new OnDemandParser().parse("{\"a\":{\"b\":[1,2]}}")) {
            OnDemandValue nested = doc.root().getAsObject().get("a");
            assertEquals("{\"b\":[1,2]}", nested.rawJson());
        }
        try (OnDemandDocument doc = new OnDemandParser().parse("42")) {
            assertEquals("42", doc.root().rawJsonToken());
        }
    }

    @Test
    void valueContainerAndPointerAccessors() {
        try (OnDemandDocument doc = new OnDemandParser().parse("{\"o\":{\"k\":1},\"a\":[2,3]}")) {
            OnDemandObject root = doc.root().getAsObject();
            assertEquals(1L, root.get("o").getAsObject().get("k").getAsLong());
        }
        try (OnDemandDocument doc = new OnDemandParser().parse("{\"a\":[2,3]}")) {
            assertEquals(3L, doc.root().getAsObject().get("a").getAsArray().get(1).getAsLong());
        }
        try (OnDemandDocument doc = new OnDemandParser().parse("{\"a\":{\"b\":9}}")) {
            assertEquals(9L, doc.root().atPointer("/a/b").getAsLong());
        }
        try (OnDemandDocument doc = new OnDemandParser().parse("[1]")) {
            JsonSyntaxException typeError = assertThrows(JsonSyntaxException.class,
                    () -> doc.root().getAsObject());
            assertEquals(JsonError.INCORRECT_TYPE, typeError.error());
            assertThrows(JsonSyntaxException.class, () -> doc.root().getAsString());
        }
        try (OnDemandDocument doc = new OnDemandParser().parse("{\"a\":1}")) {
            JsonSyntaxException pointerError = assertThrows(JsonSyntaxException.class,
                    () -> doc.root().atPointer("/missing"));
            assertEquals(JsonError.NO_SUCH_FIELD, pointerError.error());
        }
    }

    @Test
    void objectLookupSizeAndIteration() {
        try (OnDemandDocument doc = new OnDemandParser().parse("{\"a\":1,\"b\":2}")) {
            OnDemandObject object = doc.root().getAsObject();
            assertEquals(2, object.size());
            assertEquals(1L, object.get("a").getAsLong());
            assertEquals(2L, object.get("b").getAsLong());
            assertNull(object.get("missing"));
        }
        try (OnDemandDocument doc = new OnDemandParser().parse("{\"a\":1,\"b\":{\"c\":2}}")) {
            OnDemandObject object = doc.root().getAsObject();
            assertEquals(1L, object.get("a").getAsLong());
            assertNull(object.get("b").getAsObject().get("a"));
        }
        try (OnDemandDocument doc = new OnDemandParser().parse("{\"a\":1,\"b\":2}")) {
            OnDemandObject object = doc.root().getAsObject();
            assertEquals(2L, object.getUnordered("b").getAsLong());
        }
        try (OnDemandDocument doc = new OnDemandParser().parse("{\"a\":1}")) {
            OnDemandObject object = doc.root().getAsObject();
            assertNull(object.getUnordered("missing"));
        }
        try (OnDemandDocument doc = new OnDemandParser().parse("{\"x\":1,\"y\":\"s\"}")) {
            OnDemandObject object = doc.root().getAsObject();
            List<String> keys = new ArrayList<>();
            List<String> values = new ArrayList<>();
            Iterator<OnDemandField> iterator = object.iterator();
            while (iterator.hasNext()) {
                OnDemandField field = iterator.next();
                keys.add(field.getKey());
                values.add(field.getKey().equals("x")
                        ? Long.toString(field.getValue().getAsLong())
                        : field.getValue().getAsString());
            }
            assertThrows(NoSuchElementException.class, iterator::next);
            assertEquals(List.of("x", "y"), keys);
            assertEquals(List.of("1", "s"), values);
        }
    }

    @Test
    void arraySizeRandomAccessAndIteration() {
        try (OnDemandDocument doc = new OnDemandParser().parse("[10,20,30]")) {
            OnDemandArray array = doc.root().getAsArray();
            assertEquals(3, array.size());
            assertEquals(20L, array.get(1).getAsLong());
        }
        try (OnDemandDocument doc = new OnDemandParser().parse("[10,20,30]")) {
            OnDemandArray array = doc.root().getAsArray();
            List<Long> seen = new ArrayList<>();
            Iterator<OnDemandValue> iterator = array.iterator();
            while (iterator.hasNext()) {
                seen.add(iterator.next().getAsLong());
            }
            assertThrows(NoSuchElementException.class, iterator::next);
            assertEquals(List.of(10L, 20L, 30L), seen);
        }
        try (OnDemandDocument doc = new OnDemandParser().parse("[]")) {
            assertThrows(NoSuchElementException.class, () -> doc.root().getAsArray().iterator().next());
        }
    }
}
