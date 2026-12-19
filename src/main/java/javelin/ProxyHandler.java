package javelin;

import io.netty.bootstrap.Bootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOption;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.channel.socket.nio.NioSocketChannel;
import io.netty.handler.codec.TooLongFrameException;
import io.netty.handler.codec.http.DefaultFullHttpResponse;
import io.netty.handler.codec.http.FullHttpRequest;
import io.netty.handler.codec.http.FullHttpResponse;
import io.netty.handler.codec.http.HttpClientCodec;
import io.netty.handler.codec.http.HttpMethod;
import io.netty.handler.codec.http.HttpObjectAggregator;
import io.netty.handler.codec.http.HttpResponseStatus;
import io.netty.handler.codec.http.HttpServerCodec;
import io.netty.handler.codec.http.HttpVersion;
import java.net.InetSocketAddress;
import java.net.URI;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

final class ProxyHandler extends SimpleChannelInboundHandler<FullHttpRequest> {
    private final Consumer<Exchange> capture;
    private final Executor resolver;
    private final Duration timeout;
    private Channel client;
    private Channel upstream;
    private FullHttpRequest pending;
    private ScheduledFuture<?> deadline;
    private boolean tunnel;
    private boolean started;
    private boolean finished;
    private long start;
    private String method;
    private String url;
    private String requestHeaders;

    ProxyHandler(Consumer<Exchange> capture, Executor resolver, Duration timeout) {
        this.capture = capture;
        this.resolver = resolver;
        this.timeout = timeout;
    }

    @Override
    public void channelActive(ChannelHandlerContext context) {
        client = context.channel();
        deadline = context.executor().schedule(() -> {
            if (finished) {
                client.close();
            } else {
                fail(started ? HttpResponseStatus.GATEWAY_TIMEOUT : HttpResponseStatus.REQUEST_TIMEOUT);
            }
        }, timeout.toMillis(), TimeUnit.MILLISECONDS);
        client.closeFuture().addListener(done -> {
            deadline.cancel(false);
            finished = true;
            if (pending != null) {
                pending.release();
            }
            if (upstream != null) {
                upstream.close();
            }
        });
    }

    @Override
    protected void channelRead0(ChannelHandlerContext context, FullHttpRequest request) {
        // One exchange per connection avoids interleaving pipelined responses.
        if (started || finished) {
            return;
        }
        started = true;
        start = System.nanoTime();
        if (!request.decoderResult().isSuccess()) {
            fail(HttpResponseStatus.BAD_REQUEST);
            return;
        }
        if (request.headers().contains("Upgrade")) {
            fail(HttpResponseStatus.NOT_IMPLEMENTED);
            return;
        }
        tunnel = HttpMethod.CONNECT.equals(request.method());
        if (tunnel && request.content().isReadable()) {
            fail(HttpResponseStatus.BAD_REQUEST);
            return;
        }
        URI target;
        try {
            target = tunnel ? ProxyMessages.tunnelTarget(request.uri()) : ProxyMessages.target(request.uri());
        } catch (IllegalArgumentException invalid) {
            fail(HttpResponseStatus.BAD_REQUEST);
            return;
        }
        method = request.method().name();
        url = request.uri();
        if (tunnel) {
            client.config().setAutoRead(false);
            requestHeaders = "";
        } else {
            requestHeaders = ProxyMessages.describe(request.headers());
            pending = ProxyMessages.outbound(request, target);
        }
        int port = target.getPort() < 0 ? 80 : target.getPort();
        CompletableFuture.supplyAsync(() -> new InetSocketAddress(target.getHost(), port), resolver)
                .whenCompleteAsync((address, error) -> {
                    if (finished) {
                        return;
                    }
                    if (error != null || address.isUnresolved() || address.equals(client.localAddress())
                            || address.getAddress().isAnyLocalAddress()) {
                        fail(HttpResponseStatus.BAD_GATEWAY);
                        return;
                    }
                    connect(address);
                }, context.executor());
    }

    private void connect(InetSocketAddress address) {
        var connection = new Bootstrap().group(client.eventLoop()).channel(NioSocketChannel.class)
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, 5000)
                .option(ChannelOption.AUTO_READ, !tunnel)
                .handler(tunnel ? new TunnelRelay(client) : new HttpClientCodec()).connect(address);
        upstream = connection.channel();
        if (!tunnel) {
            upstream.pipeline().addLast(new HttpObjectAggregator(LocalProxy.BODY_LIMIT), new ResponseHandler());
        }
        connection.addListener(done -> {
            if (finished) {
                upstream.close();
            } else if (!done.isSuccess()) {
                fail(HttpResponseStatus.BAD_GATEWAY);
            } else if (tunnel) {
                establishTunnel();
            } else {
                upstream.writeAndFlush(pending).addListener(ChannelFutureListener.CLOSE_ON_FAILURE);
                pending = null;
            }
        });
    }

    private void establishTunnel() {
        finished = true;
        deadline.cancel(false);
        client.pipeline().remove(this);
        client.pipeline().remove(HttpObjectAggregator.class);
        client.pipeline().remove(HttpServerCodec.class);
        client.closeFuture().addListener(done -> {
            double elapsed = (System.nanoTime() - start) / 1_000_000.0;
            capture.accept(new Exchange(method, url, 200, elapsed, "", "", "HTTPS tunnel duration"));
        });
        TunnelRelay.establish(client, upstream);
        // From here the paired relays flush pending writes before closing each other.
        upstream = null;
    }

    private void fail(HttpResponseStatus status) {
        if (!finished) {
            var response = new DefaultFullHttpResponse(HttpVersion.HTTP_1_1, status);
            response.headers().set("Connection", "close").set("Content-Length", 0);
            send(response, ProxyMessages.describe(response.headers()));
        }
    }

    private void send(FullHttpResponse response, String responseHeaders) {
        finished = true;
        if (url != null) {
            double elapsed = (System.nanoTime() - start) / 1_000_000.0;
            capture.accept(new Exchange(method, url, response.status().code(), elapsed,
                    requestHeaders, responseHeaders, ""));
        }
        client.writeAndFlush(response).addListener(ChannelFutureListener.CLOSE);
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext context, Throwable error) {
        fail(error instanceof TooLongFrameException
                ? HttpResponseStatus.REQUEST_ENTITY_TOO_LARGE : HttpResponseStatus.BAD_REQUEST);
    }

    private final class ResponseHandler extends SimpleChannelInboundHandler<FullHttpResponse> {
        @Override
        protected void channelRead0(ChannelHandlerContext context, FullHttpResponse response) {
            if (finished) {
                return;
            }
            if (!response.decoderResult().isSuccess() || response.status().code() == 101) {
                fail(HttpResponseStatus.BAD_GATEWAY);
            } else if (response.status().code() >= 200) {
                send(ProxyMessages.downstream(response, method.equals("HEAD")),
                        ProxyMessages.describe(response.headers()));
            }
        }

        @Override
        public void channelInactive(ChannelHandlerContext context) {
            fail(HttpResponseStatus.BAD_GATEWAY);
        }

        @Override
        public void exceptionCaught(ChannelHandlerContext context, Throwable error) {
            fail(HttpResponseStatus.BAD_GATEWAY);
        }
    }
}
