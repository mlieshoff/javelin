package javelin;

import io.netty.handler.codec.http.DefaultFullHttpRequest;
import io.netty.handler.codec.http.DefaultFullHttpResponse;
import io.netty.handler.codec.http.FullHttpRequest;
import io.netty.handler.codec.http.FullHttpResponse;
import io.netty.handler.codec.http.HttpHeaders;
import io.netty.handler.codec.http.HttpUtil;
import io.netty.handler.codec.http.HttpVersion;
import java.net.URI;
import java.util.Set;

final class ProxyMessages {
    private static final Set<String> HOP_HEADERS = Set.of("Connection", "Proxy-Connection", "Keep-Alive",
            "Proxy-Authenticate", "Proxy-Authorization", "TE", "Trailer", "Transfer-Encoding", "Upgrade");

    static URI target(String url) {
        URI uri = URI.create(url);
        if (!"http".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null
                || uri.getFragment() != null || uri.getPort() == 0 || uri.getPort() > 65535) {
            throw new IllegalArgumentException("Invalid HTTP destination");
        }
        return uri;
    }

    static URI tunnelTarget(String authority) {
        URI uri = URI.create("https://" + authority);
        if (!authority.equals(uri.getRawAuthority()) || uri.getHost() == null || uri.getRawUserInfo() != null
                || uri.getPort() < 1 || uri.getPort() > 65535) {
            throw new IllegalArgumentException("Expected a host and port");
        }
        return uri;
    }

    static FullHttpRequest outbound(FullHttpRequest source, URI uri) {
        String path = uri.getRawPath().isEmpty() ? "/" : uri.getRawPath();
        if (uri.getRawQuery() != null) {
            path += "?" + uri.getRawQuery();
        }
        var result = new DefaultFullHttpRequest(HttpVersion.HTTP_1_1, source.method(), path,
                source.content().retainedDuplicate());
        copyHeaders(source.headers(), result.headers());
        result.headers().set("Host", uri.getRawAuthority());
        result.headers().remove("Expect");
        if (source.content().isReadable() || HttpUtil.isContentLengthSet(source)
                || HttpUtil.isTransferEncodingChunked(source)) {
            HttpUtil.setContentLength(result, result.content().readableBytes());
        }
        return result;
    }

    static FullHttpResponse downstream(FullHttpResponse source, boolean head) {
        var result = new DefaultFullHttpResponse(HttpVersion.HTTP_1_1, source.status(),
                source.content().retainedDuplicate());
        copyHeaders(source.headers(), result.headers());
        int status = source.status().code();
        if (head || status == 304) {
            if (HttpUtil.isContentLengthSet(source)) {
                HttpUtil.setContentLength(result, HttpUtil.getContentLength(source));
            }
        } else if (status != 204) {
            HttpUtil.setContentLength(result, result.content().readableBytes());
        }
        return result;
    }

    private static void copyHeaders(HttpHeaders source, HttpHeaders target) {
        target.set(source);
        HOP_HEADERS.forEach(target::remove);
        for (String value : source.getAll("Connection")) {
            for (String name : value.split(",")) {
                target.remove(name.trim());
            }
        }
        target.remove("Content-Length");
        target.set("Connection", "close");
    }

    static String describe(HttpHeaders headers) {
        StringBuilder text = new StringBuilder();
        headers.forEach(header -> text.append(header.getKey()).append(": ").append(header.getValue()).append('\n'));
        return text.toString();
    }
}
