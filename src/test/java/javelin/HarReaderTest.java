package javelin;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class HarReaderTest {
    private static final String ENTRY = """
            {"request":{"url":"https://sample@example.test/path?q=a%20b&q=2#part","method":"GET",
             "headers":[{"name":"Authorization","value":"hidden"}]},
             "response":{"status":200,"content":{"text":"hidden"},
             "headers":[{"value":"12","name":"Content-Length"},{"name":"Set-Cookie","value":"hidden"},
                         {"name":"Set-Cookie","value":"second"}]},
             "time":12.5,"timings":{"dns":-1,"wait":10}}
            """;

    @Test
    void preservesOriginalUrlAndRepeatedHeadersWithoutBodies() throws IOException {
        var expected = new Exchange("GET", "https://sample@example.test/path?q=a%20b&q=2#part", 200, 12.5,
                "Authorization: hidden\n", "Content-Length: 12\nSet-Cookie: hidden\nSet-Cookie: second\n", "wait: 10.0 ms\n");

        assertEquals(List.of(expected, expected), read(ENTRY + "," + ENTRY));
        assertEquals(List.of(), read(""));
    }

    @Test
    void rejectsMalformedArchivesWithoutPartialResults() {
        for (String invalid : List.of("{}", ENTRY + ",{}", ENTRY.replace("12.5", "-1"),
                ENTRY.replace("200", "true"), ENTRY.replace("https", "file"), "{")) {
            assertThrows(IOException.class, () -> read(invalid));
        }
    }

    @Test
    void rejectsOversizedInputAndTooManyExchanges() {
        assertThrows(IOException.class, () -> read(" ".repeat(HarReader.MAX_BYTES)));
        assertThrows(IOException.class, () -> read((ENTRY + ",").repeat(10000) + ENTRY));
    }

    private static List<Exchange> read(String entries) throws IOException {
        String json = "{\"log\":{\"entries\":[" + entries + "]}}";
        return HarReader.read(new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)));
    }
}
