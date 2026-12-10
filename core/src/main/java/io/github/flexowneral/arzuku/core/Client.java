package io.github.flexowneral.arzuku.core;

import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import static io.github.flexowneral.arzuku.core.Wire.*;

/** Android app client and offline Termux client share the same wire format. */
public final class Client {
    public static final int STATUS = Wire.STATUS, PAIR = Wire.PAIR, REVOKE = Wire.REVOKE, STOP = Wire.STOP;
    static final class Session implements Closeable {
        final Socket s; final DataInputStream in; final DataOutputStream out;
        Session(Socket s) throws IOException { this.s=s; this.in=input(s); this.out=output(s); }
        public void close() throws IOException { s.close(); }
    }
    static Session connect(int port, String token, int role, int op, byte[] body) throws IOException {
        byte[] key = unhex(token), a = random();
        if (body.length > MAX) throw new IOException("Command too long (32 KiB maximum)");
        Socket s=new Socket();
        try {
            s.connect(new InetSocketAddress(LOOP,port), 1200); s.setSoTimeout(2500); s.setTcpNoDelay(true);
            Session x=new Session(s);
            x.out.writeInt(MAGIC); x.out.writeByte(role); x.out.write(a); x.out.flush();
            byte[] b=read(x.in,SIZE), tag=read(x.in,SIZE);
            if (!MessageDigest.isEqual(tag,sign(key,1,role,a,b,0,new byte[0]))) {
                throw new IOException("ARZuku authentication failed; check the session or pair again");
            }
            x.out.writeByte(op); x.out.writeInt(body.length); x.out.write(body);
            x.out.write(sign(key,2,role,a,b,op,body)); x.out.flush();
            if (x.in.readUnsignedByte()!=0) throw new IOException("ARZuku rejected the request");
            return x;
        } catch (IOException | RuntimeException e) { close(s); throw e; }
    }
    static String control(int port, String token, int role, int op) throws IOException {
        try (Session x=connect(port, token, role, op, new byte[0])) { return x.in.readUTF(); }
    }
    public static String admin(String token, int op) throws IOException { return control(PORT,token,ADMIN,op); }
    public static String cliStatus(String token) throws IOException { return control(PORT,token,CLI,STATUS); }
    static int run(int port, String token, String command, InputStream src, OutputStream stdout, OutputStream stderr) throws IOException {
        try (Session x=connect(port,token,CLI,RUN,utf8(command))) {
            x.s.setSoTimeout(0);
            pump("arz-stdin", () -> {
                try {
                    byte[] buf = new byte[CHUNK]; int n;
                    while ((n=src.read(buf))!=-1) if (n>0) frame(x.out,INPUT,buf,n);
                    frame(x.out,EOF,new byte[0],0);
                } catch (IOException ignored) { try { x.s.shutdownOutput(); } catch (IOException ignoredAgain) {} }
            });
            while (true) {
                int kind=x.in.readUnsignedByte(), n=x.in.readInt();
                if (kind==EXIT) return n;
                if (n<0 || n>CHUNK || (kind!=OUT && kind!=ERR)) throw new IOException("Bad ARZuku frame");
                OutputStream dst=kind==OUT ? stdout : stderr;
                dst.write(read(x.in,n)); dst.flush();
            }
        }
    }
    private Client() {}
}
