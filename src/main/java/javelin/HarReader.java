package javelin;

import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.core.StreamReadFeature;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

final class HarReader {
    static final int MAX_BYTES = 8 * 1024 * 1024;
    private static final int MAX_ENTRIES = 10000;
    private static final Set<String> VISIBLE_HEADERS = Set.of("content-type", "content-length", "accept");
    private static final Set<String> PHASES = Set.of("blocked", "dns", "connect", "ssl", "send", "wait", "receive");
    private static final JsonFactory JSON = JsonFactory.builder()
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION).build();

    static List<Exchange> read(InputStream input) throws IOException {
        byte[] bytes = input.readNBytes(MAX_BYTES + 1);
        require(bytes.length <= MAX_BYTES);
        List<Exchange> exchanges = new ArrayList<>();
        try (JsonParser parser = JSON.createParser(bytes)) {
            parser.nextToken();
            fields(parser, name -> {
                if (name.equals("log")) {
                    fields(parser, key -> {
                        if (key.equals("entries")) {
                            require(parser.isExpectedStartArrayToken());
                            while (parser.nextToken() != JsonToken.END_ARRAY) {
                                require(exchanges.size() < MAX_ENTRIES && !Thread.currentThread().isInterrupted());
                                exchanges.add(new Entry().parse(parser));
                            }
                        }
                    }, "entries");
                }
            }, "log");
            require(parser.nextToken() == null);
        }
        return List.copyOf(exchanges);
    }

    private static final class Entry {
        private String method;
        private String url;
        private int status;
        private double time;
        private String request = "";
        private String response = "";
        private final StringBuilder timings = new StringBuilder();

        Exchange parse(JsonParser parser) throws IOException {
            fields(parser, name -> {
                switch (name) {
                    case "request" -> fields(parser, key -> {
                        switch (key) {
                            case "method" -> method = text(parser);
                            case "url" -> url = maskedUrl(text(parser));
                            case "headers" -> request = headers(parser);
                        }
                    }, "method", "url");
                    case "response" -> fields(parser, key -> {
                        if (key.equals("status")) {
                            require(parser.hasToken(JsonToken.VALUE_NUMBER_INT));
                            status = parser.getIntValue();
                            require(status == 0 || status >= 100 && status <= 599);
                        } else if (key.equals("headers")) {
                            response = headers(parser);
                        }
                    }, "status");
                    case "time" -> time = duration(parser);
                    case "timings" -> fields(parser, key -> {
                        if (PHASES.contains(key)) {
                            double value = duration(parser);
                            if (value >= 0) {
                                timings.append(key).append(": ").append(value).append(" ms\n");
                            }
                        }
                    });
                }
            }, "request", "response", "time");
            require(time >= 0);
            return new Exchange(method, url, status, time, request, response, timings.toString());
        }
    }

    private static String maskedUrl(String value) throws IOException {
        try {
            URI uri = URI.create(value);
            require(uri.getHost() != null && ("https".equalsIgnoreCase(uri.getScheme())
                    || "http".equalsIgnoreCase(uri.getScheme())));
            return uri.getScheme() + "://" + uri.getHost() + (uri.getPort() < 0 ? "" : ":" + uri.getPort())
                    + uri.getRawPath() + (uri.getRawQuery() == null ? "" : "?[masked]");
        } catch (IllegalArgumentException invalid) {
            throw new IOException("Invalid HAR URL");
        }
    }

    private static String headers(JsonParser parser) throws IOException {
        require(parser.isExpectedStartArrayToken());
        StringBuilder result = new StringBuilder();
        while (parser.nextToken() != JsonToken.END_ARRAY) {
            var header = new java.util.HashMap<String, String>();
            fields(parser, key -> {
                if (key.equals("name") || key.equals("value")) {
                    require(parser.hasToken(JsonToken.VALUE_STRING));
                    header.put(key, parser.getText());
                }
            }, "name", "value");
            String name = header.get("name");
            require(!name.isBlank());
            result.append(name).append(": ").append(VISIBLE_HEADERS.contains(name.toLowerCase(Locale.ROOT))
                    ? header.get("value") : "[masked]").append('\n');
        }
        return result.toString();
    }

    private static double duration(JsonParser parser) throws IOException {
        require(parser.currentToken().isNumeric());
        double value = parser.getDoubleValue();
        require(Double.isFinite(value) && (value >= 0 || value == -1));
        return value;
    }

    private static String text(JsonParser parser) throws IOException {
        require(parser.hasToken(JsonToken.VALUE_STRING) && !parser.getText().isBlank());
        return parser.getText();
    }

    private static void fields(JsonParser parser, FieldReader reader, String... required) throws IOException {
        require(parser.isExpectedStartObjectToken());
        var missing = new ArrayList<>(List.of(required));
        while (parser.nextToken() != JsonToken.END_OBJECT) {
            require(parser.hasToken(JsonToken.FIELD_NAME));
            String name = parser.currentName();
            missing.remove(name);
            require(parser.nextToken() != null);
            reader.read(name);
            parser.skipChildren();
        }
        require(missing.isEmpty());
    }

    private static void require(boolean valid) throws IOException {
        if (!valid) {
            throw new IOException("Invalid or oversized HAR archive");
        }
    }

    @FunctionalInterface
    private interface FieldReader {
        void read(String name) throws IOException;
    }
}
