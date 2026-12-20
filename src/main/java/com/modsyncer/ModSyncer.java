package com.modsyncer;

import net.neoforged.fml.common.Mod;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;

/**
 * modSyncer: el servidor sirve, por su mismo puerto, los mods y resourcepacks que los clientes necesitan;
 * el cliente los descarga antes de conectar. Protocolo: una conexión por petición, empieza con "MSYN ".
 */
@Mod(ModSyncer.ID)
public final class ModSyncer {
    public static final String ID = "modsyncer";
    public static final Logger LOG = LoggerFactory.getLogger("modSyncer");
    /** Primeros bytes de una petición. Un handshake de Minecraft nunca empieza así (el 2.º byte sería 0x00). */
    public static final String MAGIC = "MSYN ";

    public ModSyncer() {
    }

    public static String sha1(Path p) throws IOException {
        try (InputStream in = Files.newInputStream(p)) {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            byte[] buf = new byte[1 << 16];
            int n;
            while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
            return HexFormat.of().formatHex(md.digest());
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
    }
}
