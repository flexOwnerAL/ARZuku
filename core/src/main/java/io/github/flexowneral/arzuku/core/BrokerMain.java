package io.github.flexowneral.arzuku.core;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;
import static io.github.flexowneral.arzuku.core.Wire.*;

public final class BrokerMain {
    public static void main(String[] args) throws Exception {
        if (args.length!=1) throw new IllegalArgumentException("Usage: BrokerMain SESSION_DIRECTORY");
        String uid=Files.readAllLines(Paths.get("/proc/self/status"),StandardCharsets.US_ASCII).stream()
                .filter(s->s.startsWith("Uid:")).findFirst().orElse("");
        if (!uid.matches("Uid:\\s+2000\\s+2000\\s+2000\\s+2000\\s*")) {
            throw new IllegalStateException("Start ARZuku through normal ADB shell (UID 2000), not root");
        }
        Path dir=Paths.get(args[0]);
        byte[] admin=unhex(new String(Files.readAllBytes(dir.resolve("admin.key")), StandardCharsets.US_ASCII).trim());
        try (Broker broker=new Broker(PORT, admin, "/system/bin/sh")) {
            Files.write(dir.resolve("ready"), Collections.singletonList("ready"), StandardCharsets.US_ASCII, StandardOpenOption.CREATE_NEW);
            broker.serve();
        } finally {
            Files.deleteIfExists(dir.resolve("admin.key"));
            Files.deleteIfExists(dir.resolve("ready"));
        }
    }

    static final class Broker implements Closeable {
        private final byte[] admin, dummy=random();
        private final ServerSocket listener;
        private final String shell;
        private final ExecutorService pool = new ThreadPoolExecutor(12,12,0,TimeUnit.SECONDS,
                new SynchronousQueue<>(), r->{Thread t=new Thread(r,"arzuku-session"); t.setDaemon(true); return t;});
        private final Semaphore slots=new Semaphore(4);
        private final Map<Socket, Process> live=new HashMap<>();
        private byte[] cli;
        private boolean stopped;
        Broker(int port, byte[] admin, String shell) throws IOException {
            this.admin=admin; this.shell=shell;
            listener=new ServerSocket();
            try { listener.setReuseAddress(true); listener.bind(new InetSocketAddress(LOOP,port),16); }
            catch (IOException e) { Wire.close(listener); throw e; }
        }
        int port() { return listener.getLocalPort(); }
        void serve() throws IOException {
            while (!listener.isClosed()) {
                try {
                    Socket s=listener.accept();
                    try { pool.execute(()->handle(s)); }
                    catch (RejectedExecutionException ex) { Wire.close(s); }
                } catch (SocketException e) { if (!listener.isClosed()) throw e; }
            }
        }
        private synchronized byte[] key(int role) { return role==ADMIN ? admin : cli==null ? dummy : cli; }
        private synchronized boolean add(byte[] key, Socket s) {
            if (stopped || key!=cli) return false;
            live.put(s,null); return true;
        }
        private synchronized Process start(Socket s, ProcessBuilder pb) throws IOException {
            if (!live.containsKey(s)) throw new IOException("Session revoked");
            Process p=pb.start();
            live.put(s,p); return p;
        }
        private synchronized void drop(Socket s) { live.remove(s); }
        private synchronized void rotate(byte[] newKey) {
            cli=newKey;
            live.forEach((s,p)->{ Wire.close(s); if (p!=null) p.destroyForcibly(); });
            live.clear();
        }
        private synchronized boolean paired() { return cli!=null; }
        public synchronized void close() {
            stopped=true; Wire.close(listener); rotate(null); pool.shutdown();
        }
        private void handle(Socket s) {
            try (Socket ignored=s) {
                s.setSoTimeout(2200); s.setTcpNoDelay(true);
                DataInputStream in=input(s); DataOutputStream out=output(s);
                if (in.readInt()!=MAGIC) return;
                int role=in.readUnsignedByte(); if (role!=ADMIN && role!=CLI) return;
                byte[] key=key(role), a=read(in,SIZE), b=random();
                out.write(b); out.write(sign(key,1,role,a,b,0,new byte[0])); out.flush();
                int op=in.readUnsignedByte(), n=in.readInt();
                if (n<0 || n>MAX || (op!=RUN && n!=0)) return;
                byte[] bytes=read(in,n), proof=read(in,SIZE);
                if (!MessageDigest.isEqual(proof,sign(key,2,role,a,b,op,bytes))) return;
                if (role==ADMIN && op>=STATUS && op<=STOP) {
                    String result;
                    if (op==PAIR) { byte[] next=random(); rotate(next); result=hex(next); }
                    else if (op==REVOKE) { rotate(null); result="revoked"; }
                    else if (op==STOP) result="stopped";
                    else result=paired() ? "paired" : "ready";
                    out.writeByte(0); out.writeUTF(result); out.flush();
                    if (op==STOP) close();
                } else if (role==CLI && (op==STATUS || op==RUN) && add(key,s)) {
                    try {
                        if (op==STATUS) { out.writeByte(0); out.writeUTF("shell"); out.flush(); }
                        else if (slots.tryAcquire()) {
                            try { execute(s,in,out,new String(bytes,StandardCharsets.UTF_8)); }
                            finally { slots.release(); }
                        } else { out.writeByte(1); out.flush(); }
                    } finally { drop(s); }
                }
            } catch (IOException ignored) { }
        }
        private void execute(Socket s, DataInputStream in, DataOutputStream out, String cmd) throws IOException {
            ProcessBuilder pb=cmd.isEmpty() ? new ProcessBuilder(shell,"-i") : new ProcessBuilder(shell,"-c",cmd);
            if (shell.startsWith("/system/")) {
                pb.environment().put("PATH","/system/bin:/system/xbin:/vendor/bin");
                pb.environment().put("HOME","/data/local/tmp");
                pb.directory(new File("/data/local/tmp"));
            }
            Process p=start(s,pb);
            try {
                s.setSoTimeout(0); out.writeByte(0); out.flush();
                pump("broker-stdin",()->{
                    try (OutputStream dst=p.getOutputStream()) {
                        boolean ended=false;
                        while (true) {
                            int kind=in.readUnsignedByte(), n=in.readInt();
                            if (kind==EOF && n==0 && !ended) { ended=true; dst.close(); }
                            else if (kind==INPUT && n>0 && n<=CHUNK && !ended) {
                                byte[] chunk=read(in,n);
                                try { dst.write(chunk); dst.flush(); } catch (IOException pipeClosed) { /* child closed stdin */ }
                            } else throw new IOException("Invalid stdin frame");
                        }
                    } catch (IOException disconnected) { p.destroyForcibly(); }
                });
                Thread stdout=send(p.getInputStream(),out,OUT,p,s), stderr=send(p.getErrorStream(),out,ERR,p,s);
                try {
                    int exit=p.waitFor(); stdout.join(); stderr.join();
                    synchronized (out) { out.writeByte(EXIT); out.writeInt(exit); out.flush(); }
                } catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
            } finally { p.destroyForcibly(); }
        }
        private Thread send(InputStream stream, DataOutputStream out, int kind, Process p, Socket s) {
            return pump("broker-output",()->{
                try (InputStream src=stream) {
                    byte[] buf=new byte[CHUNK]; int n;
                    while ((n=src.read(buf))!=-1) if (n>0) frame(out,kind,buf,n);
                } catch (IOException e) { p.destroyForcibly(); Wire.close(s); }
            });
        }
    }
    private BrokerMain() {}
}
