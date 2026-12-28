package com.aesoltec.AfroWebServ;
import java.net.*;
import java.util.*;

class Nets {
    /** Réseaux IPv4 du téléphone (Wi-Fi, VPN) pour la recherche de routeurs. */
    static String list() {
        StringBuilder out = new StringBuilder("[");
        try {
            for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!n.isUp() || n.isLoopback() || n.getName().startsWith("rmnet") || n.getName().startsWith("ccmni")) continue;
                for (InterfaceAddress a : n.getInterfaceAddresses()) {
                    if (!(a.getAddress() instanceof Inet4Address)) continue;
                    byte[] ip = a.getAddress().getAddress();
                    int prefix = a.getNetworkPrefixLength();
                    int value = java.nio.ByteBuffer.wrap(ip).getInt();
                    int mask = prefix == 0 ? 0 : -1 << (32 - prefix);
                    String broadcast = InetAddress.getByAddress(java.nio.ByteBuffer.allocate(4).putInt(value | ~mask).array()).getHostAddress();
                    if (out.length() > 1) out.append(',');
                    out.append("{\"net\":\"").append(ip[0] & 255).append('.').append(ip[1] & 255).append('.').append(ip[2] & 255)
                       .append(".0/24\",\"bc\":\"").append(broadcast).append("\",\"vpn\":")
                       .append(n.getName().startsWith("tun") || n.getName().startsWith("zt")).append('}');
                }
            }
        } catch (Exception ignored) { }
        return out.append(']').toString();
    }
}
