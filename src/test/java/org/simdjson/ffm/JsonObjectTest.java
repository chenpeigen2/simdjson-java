package org.simdjson.ffm;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class JsonObjectTest {

    @Test
    void getHasSizeIsEmpty() {
        JsonObject object = JsonParser.parseString("{\"a\":1,\"b\":2}").getAsJsonObject();
        assertEquals(2, object.size());
        assertFalse(object.isEmpty());
        assertEquals(1, object.get("a").getAsInt());
        assertNull(object.get("missing"));
        assertTrue(object.has("b"));
        assertFalse(object.has("missing"));

        JsonObject empty = JsonParser.parseString("{}").getAsJsonObject();
        assertTrue(empty.isEmpty());
        assertEquals(0, empty.size());
    }

    @Test
    void keySetEntrySetAndAsMapPreserveOrder() {
        JsonObject object = JsonParser.parseString("{\"z\":1,\"a\":2,\"m\":3}").getAsJsonObject();

        Set<String> keys = object.keySet();
        assertEquals(List.of("z", "a", "m"), new ArrayList<>(keys));
        assertThrows(UnsupportedOperationException.class, () -> keys.add("x"));

        Map<String, JsonElement> map = object.asMap();
        assertEquals(List.of("z", "a", "m"), new ArrayList<>(map.keySet()));
        assertEquals(2, map.get("a").getAsInt());
        assertThrows(UnsupportedOperationException.class, () -> map.put("x", null));

        List<String> entryKeys = new ArrayList<>();
        List<Integer> entryValues = new ArrayList<>();
        for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
            entryKeys.add(entry.getKey());
            entryValues.add(entry.getValue().getAsInt());
        }
        assertEquals(List.of("z", "a", "m"), entryKeys);
        assertEquals(List.of(1, 2, 3), entryValues);
        assertThrows(UnsupportedOperationException.class, () -> object.entrySet().add(null));
    }
}
