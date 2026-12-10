package io.github.flexowneral.arzuku.core;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

final class Wire {
    static final int PORT = 37187, MAGIC = 0x41525A31, SIZE = 32, MAX = 32768, CHUNK = 8192;
    static final int ADMIN = 1, CLI = 2, STATUS = 1, PAIR = 2, REVOKE = 3, STOP = 4, RUN = 8;
    static final int OUT = 1, ERR = 2, EXIT = 3, INPUT = 4, EOF = 5;
    static final SecureRandom RNG = new SecureRandom();
    static final InetAddress LOOP;
    static { try { LOOP = InetAddress.getByAddress(new byte[]{127,0,0,1}); }
        catch (UnknownHostException e) { throw new AssertionError(e); } }
    static byte[] random() { byte[] x = new byte[SIZE]; RNG.nextBytes(x); return x; }
    static byte[] read(DataInputStream in, int n) throws IOException {
        byte[] v = new byte[n]; in.readFully(v); return v;
    }
    static byte[] sign(byte[] key, int direction, int role, byte[] a, byte[] b, int op, byte[] payload) {
        try {
            Mac m = Mac.getInstance("HmacSHA256"); m.init(new SecretKeySpec(key,"HmacSHA256"));
            m.update("ARZuku/1\0".getBytes(StandardCharsets.US_ASCII));
            m.update((byte)direction); m.update((byte)role); m.update(a); m.update(b);
            m.update((byte)op); return m.doFinal(payload);
        } catch (GeneralSecurityException ex) { throw new IllegalStateException(ex); }
    }
    static String hex(byte[] x) {
        char[] chars = "0123456789abcdef".toCharArray(), out = new char[x.length * 2];
        for (int i=0; i<x.length; i++) { out[2*i]=chars[(x[i]&255)>>>4]; out[2*i+1]=chars[x[i]&15]; }
        return new String(out);
    }
    static byte[] unhex(String x) {
        if (x==null || !x.matches("[0-9a-f]{64}")) throw new IllegalArgumentException("Invalid ARZuku key");
        byte[] out = new byte[SIZE];
        for (int i=0;i<SIZE;i++) out[i]=(byte) Integer.parseInt(x.substring(2*i,2*i+2),16);
        return out;
    }
    static byte[] utf8(String s) { return s.getBytes(StandardCharsets.UTF_8); }
    static DataInputStream input(Socket s) throws IOException { return new DataInputStream(new BufferedInputStream(s.getInputStream())); }
    static DataOutputStream output(Socket s) throws IOException { return new DataOutputStream(new BufferedOutputStream(s.getOutputStream())); }
    static void frame(DataOutputStream out, int kind, byte[] data, int length) throws IOException {
        synchronized (out) { out.writeByte(kind); out.writeInt(length); out.write(data,0,length); out.flush(); }
    }
    static void close(Closeable c) { try { c.close(); } catch (IOException ignored) {} }
    static Thread pump(String name, Runnable r) { Thread t=new Thread(r,name); t.setDaemon(true); t.start(); return t; }
    private Wire() {}
}
