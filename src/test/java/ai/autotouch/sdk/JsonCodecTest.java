package ai.autotouch.sdk;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JsonCodecTest {

    @Test
    void serializesAndParsesPrimitivesAndContainers() {
        Map<String, Object> nested = new LinkedHashMap<>();
        nested.put("str", "hello");
        nested.put("int", 42);
        nested.put("long", 9_000_000_000L);
        nested.put("double", 3.14);
        nested.put("boolTrue", true);
        nested.put("boolFalse", false);
        nested.put("nil", null);
        nested.put("list", Arrays.asList("a", 1, false, null));
        nested.put("arr", new String[]{"x", "y"});

        String json = JsonCodec.toJson(nested);
        Map<String, Object> parsed = JsonCodec.parseObject(json);

        assertEquals("hello", parsed.get("str"));
        assertEquals(42L, parsed.get("int"));
        assertEquals(9_000_000_000L, parsed.get("long"));
        assertEquals(3.14, (Double) parsed.get("double"), 1e-9);
        assertEquals(Boolean.TRUE, parsed.get("boolTrue"));
        assertEquals(Boolean.FALSE, parsed.get("boolFalse"));
        assertNull(parsed.get("nil"));
        assertEquals(Arrays.asList("a", 1L, Boolean.FALSE, null), parsed.get("list"));
        assertEquals(Arrays.asList("x", "y"), parsed.get("arr"));
    }

    @Test
    void escapesAndUnescapesSpecialCharactersAndUnicode() {
        String original = "Quote: \" Backslash: \\ Lines:\r\n\t\b\f Control:\u0001\u001f Unicode: caf\u00e9 \uD83D\uDE80";
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("text", original);

        String json = JsonCodec.toJson(payload);
        assertTrue(json.contains("\\\""));
        assertTrue(json.contains("\\\\"));
        assertTrue(json.contains("\\r\\n\\t\\b\\f"));
        assertTrue(json.contains("\\u0001"));
        assertTrue(json.contains("\\u001f"));

        Map<String, Object> parsed = JsonCodec.parseObject(json);
        assertEquals(original, parsed.get("text"));
    }

    @Test
    void parsesUnicodeEscapesIncludingSurrogatePairs() {
        Map<String, Object> parsed = JsonCodec.parseObject("{\"emoji\":\"\\uD83D\\uDE80\",\"slash\":\"a\\/b\"}");
        assertEquals("\uD83D\uDE80", parsed.get("emoji"));
        assertEquals("a/b", parsed.get("slash"));
    }

    @Test
    void parsesNegativeAndScientificNumbers() {
        Map<String, Object> parsed = JsonCodec.parseObject("{\"neg\":-12,\"exp\":1.5e2,\"negExp\":-2.5E-1,\"zero\":0}");
        assertEquals(-12L, parsed.get("neg"));
        assertEquals(150.0, (Double) parsed.get("exp"), 1e-9);
        assertEquals(-0.25, (Double) parsed.get("negExp"), 1e-9);
        assertEquals(0L, parsed.get("zero"));
    }

    @Test
    void parsesEmptyObjectsAndArraysWithWhitespace() {
        Map<String, Object> parsed = JsonCodec.parseObject(" { \"obj\" : { } , \"arr\" : [ ] } ");
        assertTrue(((Map<?, ?>) parsed.get("obj")).isEmpty());
        assertTrue(((List<?>) parsed.get("arr")).isEmpty());
    }

    @Test
    void rejectsNonFiniteNumbersOnSerialize() {
        assertThrows(IllegalArgumentException.class, () -> JsonCodec.toJson(Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> JsonCodec.toJson(Double.POSITIVE_INFINITY));
        assertThrows(IllegalArgumentException.class, () -> JsonCodec.toJson(Float.NEGATIVE_INFINITY));
    }

    @Test
    void rejectsInvalidJsonInputs() {
        assertThrows(IllegalArgumentException.class, () -> JsonCodec.parse(null));
        assertThrows(IllegalArgumentException.class, () -> JsonCodec.parse(""));
        assertThrows(IllegalArgumentException.class, () -> JsonCodec.parse("{\"a\":1} trailing"));
        assertThrows(IllegalArgumentException.class, () -> JsonCodec.parse("{\"a\":01}"));
        assertThrows(IllegalArgumentException.class, () -> JsonCodec.parse("{\"a\":\"unterminated"));
        assertThrows(IllegalArgumentException.class, () -> JsonCodec.parse("{\"a\":\"raw\nnewline\"}"));
        assertThrows(IllegalArgumentException.class, () -> JsonCodec.parseObject("[1,2,3]"));
    }
}
