package com.oastudio.api.security;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.HexFormat;

/**
 * Key for per-client limits. One IPv6 user usually owns a whole /64, so IPv6 addresses
 * are grouped by their /64 prefix; otherwise one visitor could rotate addresses to skip a limit.
 */
public final class ClientIp {

    private ClientIp() {}

    public static String key(String remoteAddr) {
        if (remoteAddr == null || remoteAddr.isBlank()) {
            return "";
        }
        try {
            // getRemoteAddr() is always an IP literal, so this never does a DNS lookup
            InetAddress address = InetAddress.getByName(remoteAddr);
            if (address instanceof Inet6Address) {
                byte[] bytes = address.getAddress();
                return HexFormat.of().formatHex(bytes, 0, 8) + "::/64";
            }
            return address.getHostAddress();
        } catch (UnknownHostException e) {
            return remoteAddr;
        }
    }
}
