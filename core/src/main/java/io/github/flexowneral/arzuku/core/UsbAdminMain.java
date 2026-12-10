package io.github.flexowneral.arzuku.core;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;

/** Keeps the ADB-only recovery path on the same authenticated protocol. */
public final class UsbAdminMain {
    public static void main(String[] args) throws Exception {
        if (args.length!=1) throw new IllegalArgumentException("Usage: UsbAdminMain SESSION_DIRECTORY");
        String key=new String(Files.readAllBytes(Paths.get(args[0],"admin.key")),StandardCharsets.US_ASCII).trim();
        try { System.out.println(Client.admin(key,Client.STOP)); }
        catch (java.net.ConnectException notRunning) {
            // Port refused: readiness was stale (e.g. after reboot).
            Files.deleteIfExists(Paths.get(args[0],"ready"));
        }
    }
    private UsbAdminMain() {}
}
