/*
 * Copyright (C) 2020 The zfoo Authors
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the License is distributed
 * on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and limitations under the License.
 */

package com.zfoo.net.core.udp;

import com.zfoo.net.core.AbstractClient;
import com.zfoo.net.core.HostAndPort;
import com.zfoo.net.handler.codec.udp.UdpCodecHandler;
import com.zfoo.net.session.Session;
import com.zfoo.net.util.SessionUtils;
import com.zfoo.protocol.exception.RunException;
import io.netty.bootstrap.Bootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelOption;
import io.netty.channel.epoll.Epoll;
import io.netty.channel.epoll.EpollDatagramChannel;
import io.netty.channel.socket.nio.NioDatagramChannel;

/**
 * @author godotg
 */
public class UdpClient extends AbstractClient<Channel> {

    public UdpClient(HostAndPort host) {
        super(host);
    }

    @Override
    public synchronized Session start() {
        this.bootstrap = new Bootstrap();
        this.bootstrap.group(nioEventLoopGroup)
                .channel(Epoll.isAvailable() ? EpollDatagramChannel.class : NioDatagramChannel.class)
                .option(ChannelOption.SO_BROADCAST, true)
                .handler(this);

        // bind(0) lets the OS pick a random available port
        var channelFuture = bootstrap.bind(0);
        channelFuture.syncUninterruptibly();

        if (channelFuture.cause() != null) {
            throw new RuntimeException(channelFuture.cause());
        }

        if (!channelFuture.isSuccess() || !channelFuture.channel().isActive()) {
            throw new RunException("[{}] started failed", this.getClass().getSimpleName());
        }

        // BaseRouteHandler.channelActive creates the session on the event loop after the bind completes.
        // Look it up on the same event loop, so the lookup runs after channelActive instead of racing it.
        var channel = channelFuture.channel();
        var session = channel.eventLoop().submit(() -> SessionUtils.getSession(channel)).syncUninterruptibly().getNow();
        if (session == null) {
            channel.close();
            throw new RunException("[{}] started failed, session not created", this.getClass().getSimpleName());
        }
        return session;
    }

    @Override
    protected void initChannel(Channel channel) {
        channel.pipeline().addLast(new UdpCodecHandler());
        channel.pipeline().addLast(new UdpRouteHandler());
    }
}
