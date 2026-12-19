package javelin;

import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.handler.timeout.IdleStateEvent;
import io.netty.handler.timeout.IdleStateHandler;
import java.nio.charset.StandardCharsets;

final class TunnelRelay extends ChannelInboundHandlerAdapter {
    private static final int IDLE_SECONDS = 120;
    private final Channel peer;

    TunnelRelay(Channel peer) {
        this.peer = peer;
    }

    static void establish(Channel client, Channel upstream) {
        client.pipeline().addLast(new IdleStateHandler(0, 0, IDLE_SECONDS), new TunnelRelay(upstream));
        upstream.pipeline().addFirst(new IdleStateHandler(0, 0, IDLE_SECONDS));
        var established = Unpooled.copiedBuffer("HTTP/1.1 200 Connection Established\r\n\r\n",
                StandardCharsets.US_ASCII);
        client.writeAndFlush(established).addListener((ChannelFutureListener) sent -> {
            if (sent.isSuccess()) {
                client.read();
                upstream.read();
            } else {
                client.close();
            }
        });
    }

    @Override
    public void channelRead(ChannelHandlerContext context, Object message) {
        peer.write(message).addListener(ChannelFutureListener.CLOSE_ON_FAILURE);
    }

    @Override
    public void channelReadComplete(ChannelHandlerContext context) {
        // Wait for the whole batch to drain before reading more from this socket.
        peer.writeAndFlush(Unpooled.EMPTY_BUFFER).addListener((ChannelFutureListener) write -> {
            if (write.isSuccess()) {
                context.read();
            } else {
                context.close();
            }
        });
    }

    @Override
    public void channelInactive(ChannelHandlerContext context) {
        if (peer.isActive()) {
            peer.writeAndFlush(Unpooled.EMPTY_BUFFER).addListener(ChannelFutureListener.CLOSE);
        }
    }

    @Override
    public void userEventTriggered(ChannelHandlerContext context, Object event) {
        if (event instanceof IdleStateEvent) {
            context.close();
        } else {
            context.fireUserEventTriggered(event);
        }
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext context, Throwable error) {
        context.close();
    }
}
