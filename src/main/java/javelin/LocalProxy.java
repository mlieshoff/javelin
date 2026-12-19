package javelin;

import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.group.DefaultChannelGroup;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.handler.codec.TooLongFrameException;
import io.netty.handler.codec.http.HttpMessage;
import io.netty.handler.codec.http.HttpObjectAggregator;
import io.netty.handler.codec.http.HttpServerCodec;
import io.netty.util.concurrent.ImmediateEventExecutor;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Semaphore;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

final class LocalProxy implements AutoCloseable {
    static final int BODY_LIMIT = 2 * 1024 * 1024;
    private final NioEventLoopGroup loops = new NioEventLoopGroup(2);
    private final DefaultChannelGroup channels = new DefaultChannelGroup(ImmediateEventExecutor.INSTANCE, true);
    private final Semaphore slots = new Semaphore(16);
    private final ThreadPoolExecutor resolver = new ThreadPoolExecutor(4, 4, 0, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(16), Thread.ofVirtual().factory());
    private final int port;

    LocalProxy(Consumer<Exchange> capture) throws InterruptedException {
        this(capture, Duration.ofSeconds(30));
    }

    LocalProxy(Consumer<Exchange> capture, Duration timeout) throws InterruptedException {
        try {
            var binding = new ServerBootstrap().group(loops).channel(NioServerSocketChannel.class)
                    .childHandler(new ChannelInitializer<Channel>() {
                        @Override
                        protected void initChannel(Channel client) {
                            if (!slots.tryAcquire()) {
                                client.close();
                                return;
                            }
                            channels.add(client);
                            client.closeFuture().addListener(done -> slots.release());
                            client.pipeline().addLast(new HttpServerCodec(), new RequestAggregator(),
                                    new ProxyHandler(capture, resolver, timeout));
                        }
                    }).bind("127.0.0.1", 0);
            channels.add(binding.channel());
            port = ((InetSocketAddress) binding.sync().channel().localAddress()).getPort();
        } catch (Throwable failure) {
            close();
            throw failure;
        }
    }

    private static final class RequestAggregator extends HttpObjectAggregator {
        RequestAggregator() {
            super(BODY_LIMIT, true);
        }

        @Override
        protected void handleOversizedMessage(ChannelHandlerContext context, HttpMessage message) {
            context.fireExceptionCaught(new TooLongFrameException());
        }
    }

    int port() {
        return port;
    }

    void awaitTermination() throws InterruptedException {
        loops.terminationFuture().sync();
    }

    @Override
    public void close() {
        channels.close();
        resolver.shutdownNow();
        loops.shutdownGracefully(0, 2, TimeUnit.SECONDS);
    }
}
