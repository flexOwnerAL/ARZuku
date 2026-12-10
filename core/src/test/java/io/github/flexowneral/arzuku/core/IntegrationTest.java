package io.github.flexowneral.arzuku.core;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import static io.github.flexowneral.arzuku.core.Wire.*;

public final class IntegrationTest {
    public static void main(String[] args) throws Exception {
        final byte[] key=random(); final String admin=hex(key);
        try (BrokerMain.Broker broker=new BrokerMain.Broker(0,key,"/bin/sh")) {
            int port=broker.port();
            check(port>0,"bound port");
            Thread daemon=pump("test-broker",()->{ try { broker.serve(); } catch (IOException e) { throw new AssertionError(e); }});
            check("ready".equals(Client.control(port,admin,ADMIN,STATUS)),"initial status");
            denied(()->Client.control(port,hex(random()),CLI,STATUS),"unpaired client");
            denied(()->Client.control(port,hex(random()),ADMIN,PAIR),"unauthorized pairing");
            String first=Client.control(port,admin,ADMIN,PAIR);
            check("paired".equals(Client.control(port,admin,ADMIN,STATUS)),"paired status");
            check("shell".equals(Client.control(port,first,CLI,STATUS)),"CLI authentication");
            denied(()->Client.control(port,first,ADMIN,STOP),"CLI cannot administer");
            denied(()->Client.control(port,admin,CLI,STATUS),"distinct admin credential");
            denied(()->Client.control(port,first,CLI,PAIR),"CLI cannot pair");
            ByteArrayOutputStream out=new ByteArrayOutputStream(), err=new ByteArrayOutputStream();
            int code=Client.run(port,first,"cat; printf diagnostic >&2; exit 23",new ByteArrayInputStream(utf8("тест / stdin")),out,err);
            check(code==23,"exit code propagation");
            check("тест / stdin".equals(new String(out.toByteArray(),StandardCharsets.UTF_8)),"stdin / stdout UTF-8");
            check("diagnostic".equals(new String(err.toByteArray(),StandardCharsets.UTF_8)),"separate stderr");
            out.reset();
            byte[] bulk=new byte[65537]; randomFill(bulk);
            check(Client.run(port,first,"cat",new ByteArrayInputStream(bulk),out,err)==0,"large frame sequence");
            check(java.util.Arrays.equals(bulk,out.toByteArray()),"binary round-trip");
            // A valid challenge/proof from an earlier connection must not replay.
            replay(port,first);
            String next=Client.control(port,admin,ADMIN,PAIR);
            denied(()->Client.control(port,first,CLI,STATUS),"old key after rotation");
            try (Client.Session running=Client.connect(port,next,CLI,RUN,utf8("printf x; exec sleep 45"))) {
                check(running.in.readUnsignedByte()==OUT && running.in.readInt()==1 && running.in.readByte()=='x',"long session started");
                check("revoked".equals(Client.control(port,admin,ADMIN,REVOKE)),"revoke response");
                check(running.in.read()==-1,"active connection closed on revoke");
            }
            denied(()->Client.control(port,next,CLI,STATUS),"revoked key");
            check("stopped".equals(Client.control(port,admin,ADMIN,STOP)),"stop response");
            daemon.join(3000); check(!daemon.isAlive(),"stop closes socket listener");
        }
        System.out.println("PASS: authentication, role separation, replay rejection, stdio, exit status, key rotation, revocation, stop");
    }
    private static void replay(int port,String token) throws IOException {
        byte[] key=unhex(token), nonce=random(), proof;
        try (Socket s=new Socket(LOOP,port)) {
            DataInputStream in=input(s); DataOutputStream out=output(s);
            out.writeInt(MAGIC); out.writeByte(CLI); out.write(nonce); out.flush();
            byte[] b=read(in,SIZE); read(in,SIZE);
            proof=sign(key,2,CLI,nonce,b,STATUS,new byte[0]);
        }
        try (Socket s=new Socket(LOOP,port)) {
            s.setSoTimeout(2500); DataInputStream in=input(s); DataOutputStream out=output(s);
            out.writeInt(MAGIC); out.writeByte(CLI); out.write(nonce); out.flush(); read(in,SIZE*2);
            out.writeByte(STATUS); out.writeInt(0); out.write(proof); out.flush();
            check(in.read()==-1,"replayed proof rejected");
        }
    }
    private static void randomFill(byte[] data) { new java.util.Random(0).nextBytes(data); }
    private static void check(boolean yes,String label) { if (!yes) throw new AssertionError(label); }
    private interface IO { void run() throws IOException; }
    private static void denied(IO op,String label) throws IOException {
        try { op.run(); } catch (IOException denied) { return; }
        throw new AssertionError("Expected rejection: "+label);
    }
}
