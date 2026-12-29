package com.terrawatch.gateway;

import java.net.InetAddress;
import java.net.InetSocketAddress;

import io.netty.handler.codec.http.HttpRequest;
import io.netty.handler.ipfilter.IpFilterRuleType;
import io.netty.handler.ipfilter.IpSubnetFilterRule;
import io.netty.util.NetUtil;
import reactor.netty.http.server.ConnectionInfo;
import reactor.netty.http.server.HttpServer;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.reactor.netty.NettyServerCustomizer;
import org.springframework.stereotype.Component;

/**
 * Finds out who is visiting when our web server stands in front of us. Without this, all
 * visitors would seem to have the same address and share one limit, so one of them could
 * lock out all others.
 * <p>
 * Visitors can send the same header with any content. We therefore believe it only from
 * our web server, and only the last entry, which that server has written itself.
 */
@Component
class VisitorAddress implements NettyServerCustomizer {

	private final IpSubnetFilterRule trustedProxy;

	/** One address, or a range such as 10.0.0.0/8 where addresses change, as in Kubernetes. */
	VisitorAddress(@Value("${terrawatch.trusted-proxy}") String trustedProxy) {
		this.trustedProxy = trustedProxy.isEmpty() ? null : new IpSubnetFilterRule(
				trustedProxy.contains("/") ? trustedProxy : trustedProxy + "/32", IpFilterRuleType.ACCEPT);
	}

	@Override
	public HttpServer apply(HttpServer server) {
		return (this.trustedProxy == null) ? server : server.forwarded(this::find);
	}

	private ConnectionInfo find(ConnectionInfo connection, HttpRequest request) {
		InetSocketAddress sender = connection.getRemoteAddress();
		String header = String.join(",", request.headers().getAll("X-Forwarded-For"));
		if (sender == null || sender.getAddress() == null
				|| !this.trustedProxy.matches(sender) || header.isEmpty()) {
			return connection;
		}
		String last = header.substring(header.lastIndexOf(',') + 1).strip();
		InetAddress visitor = NetUtil.createInetAddressFromIpAddressString(last);
		return (visitor != null) ? connection.withRemoteAddress(new InetSocketAddress(visitor, sender.getPort()))
				: connection;
	}

}
