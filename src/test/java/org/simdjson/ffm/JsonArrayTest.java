package org.simdjson.ffm;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;
import org.junit.jupiter.api.Test;

class JsonArrayTest {

    @Test
    void getSizeIsEmpty() {
        JsonArray array = JsonParser.parseString("[\"a\",\"b\",\"c\"]").getAsJsonArray();
        assertEquals(3, array.size());
        assertFalse(array.isEmpty());
        assertEquals("a", array.get(0).getAsString());
        assertEquals("c", array.get(2).getAsString());
        assertThrows(IndexOutOfBoundsException.class, () -> array.get(3));
        assertThrows(IndexOutOfBoundsException.class, () -> array.get(-1));

        JsonArray empty = JsonParser.parseString("[]").getAsJsonArray();
        assertTrue(empty.isEmpty());
        assertEquals(0, empty.size());
        assertThrows(IndexOutOfBoundsException.class, () -> empty.get(0));
    }

    @Test
    void iteratorAndAsList() {
        JsonArray array = JsonParser.parseString("[10,20,30]").getAsJsonArray();

        List<Integer> iterated = new ArrayList<>();
        Iterator<JsonElement> iterator = array.iterator();
        while (iterator.hasNext()) {
            iterated.add(iterator.next().getAsInt());
        }
        assertFalse(iterator.hasNext());
        assertThrows(NoSuchElementException.class, iterator::next);
        assertEquals(List.of(10, 20, 30), iterated);

        List<JsonElement> list = array.asList();
        assertEquals(3, list.size());
        assertEquals(20, list.get(1).getAsInt());
        assertThrows(UnsupportedOperationException.class, () -> list.add(null));
    }
}
