package com.modsyncer.client;

import java.net.InetSocketAddress;
import java.util.Hashtable;
import javax.naming.directory.Attribute;
import javax.naming.directory.InitialDirContext;

/** "host", "host:puerto" o registro SRV (_minecraft._tcp), como hace Minecraft. */
public final class Addr {
    private Addr() {
    }

    public static InetSocketAddress resolve(String s) {
        s = s.trim();
        String host = s;
        int port = -1;
        if (s.startsWith("[")) {
            int e = s.indexOf(']');
            host = s.substring(1, e);
            if (s.length() > e + 2 && s.charAt(e + 1) == ':') port = Integer.parseInt(s.substring(e + 2));
        } else if (s.indexOf(':') > 0 && s.indexOf(':') == s.lastIndexOf(':')) {
            host = s.substring(0, s.indexOf(':'));
            try {
                port = Integer.parseInt(s.substring(s.indexOf(':') + 1));
            } catch (NumberFormatException ignored) {
            }
        }
        if (port < 0) {
            try {
                Hashtable<String, String> env = new Hashtable<>();
                env.put("java.naming.factory.initial", "com.sun.jndi.dns.DnsContextFactory");
                env.put("com.sun.jndi.dns.timeout.initial", "1000");
                env.put("com.sun.jndi.dns.timeout.retries", "1");
                Attribute a = new InitialDirContext(env).getAttributes("dns:_minecraft._tcp." + host, new String[]{"SRV"}).get("srv");
                if (a != null) {
                    String[] p = a.get().toString().split(" ");
                    String h = p[3].endsWith(".") ? p[3].substring(0, p[3].length() - 1) : p[3];
                    return new InetSocketAddress(h, Integer.parseInt(p[2]));
                }
            } catch (Throwable ignored) {
            }
            port = 25565;
        }
        return new InetSocketAddress(host, port);
    }
}
