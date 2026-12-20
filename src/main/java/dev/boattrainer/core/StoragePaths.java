package dev.boattrainer.core;

import java.net.IDN;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;

public final class StoragePaths {
    private StoragePaths() { }
    public static Path singlePlayer(Path gameDirectory, Path worldDirectory) {
        return saves(gameDirectory).resolve("worlds").resolve(portableFolder(worldDirectory.toAbsolutePath().normalize().getFileName().toString()));
    }
    public static Path server(Path gameDirectory, String address) {
        return saves(gameDirectory).resolve("servers").resolve(serverFolder(address));
    }
    private static Path saves(Path gameDirectory) {
        return gameDirectory.toAbsolutePath().normalize().resolve("boat-telemetry/saves");
    }
    /** Version 0.3.0 locations are read only as migration sources. */
    public static Path previousSinglePlayer(Path worldDirectory) {
        return worldDirectory.toAbsolutePath().normalize().resolve("boat-telemetry");
    }
    public static Path previousServer(Path gameDirectory, String address) {
        return gameDirectory.toAbsolutePath().normalize().resolve("saves/servers")
                .resolve(serverFolder(address)).resolve("boat-telemetry");
    }
    public static String canonicalServerAddress(String address) {
        String value = address.strip().toLowerCase(Locale.ROOT);
        if (value.isEmpty()) throw new IllegalArgumentException("Missing server address");
        String host = value, port = "";
        if (value.startsWith("[") && value.contains("]")) {
            int end = value.indexOf(']');
            host = value.substring(1, end);
            port = value.substring(end + 1);
            if (port.startsWith(":")) port = port.substring(1);
        } else if (value.indexOf(':') == value.lastIndexOf(':') && value.indexOf(':') >= 0) {
            int split = value.indexOf(':'); host = value.substring(0, split); port = value.substring(split + 1);
        }
        if (host.contains(":")) host = "[" + host + "]";
        else {
            if (host.endsWith(".")) host = host.substring(0, host.length() - 1);
            try { host = IDN.toASCII(host).toLowerCase(Locale.ROOT); }
            catch (IllegalArgumentException ignored) { } // Preserve unusual host names; the path encoder still handles them safely.
        }
        if (host.isBlank() || host.equals(".") || host.equals("..")) throw new IllegalArgumentException("Missing server host");
        if (!port.isEmpty()) {
            try { port = Integer.toString(Integer.parseInt(port)); }
            catch (NumberFormatException ignored) { }
        }
        return host + (port.isEmpty() || port.equals("25565") ? "" : ":" + port);
    }
    /** Percent encoding is readable, injective for ordinary addresses, and safe on Windows as well as Unix. */
    public static String serverFolder(String address) {
        return portableFolder(canonicalServerAddress(address));
    }
    private static String portableFolder(String canonical) {
        StringBuilder encoded = new StringBuilder();
        for (byte b : canonical.getBytes(StandardCharsets.UTF_8)) {
            int c = b & 255;
            if (c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c >= '0' && c <= '9' || c == '-' || c == '_' || c == '.') encoded.append((char) c);
            else encoded.append('%').append(HexFormat.of().withUpperCase().toHexDigits(b));
        }
        String folder = encoded.toString();
        if (folder.endsWith(".")) folder = folder.substring(0, folder.length() - 1) + "%2E";
        String base = folder.split("\\.", 2)[0].toUpperCase(Locale.ROOT);
        if (folder.equals(".") || folder.equals("..") || base.matches("CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9]"))
            folder = "%" + HexFormat.of().withUpperCase().toHexDigits((byte) folder.charAt(0)) + folder.substring(1);
        // Extremely long addresses exceed filesystem component limits after encoding.
        if (folder.length() > 180) {
            try { folder = "~" + HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8))); }
            catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
        }
        return folder;
    }
}
