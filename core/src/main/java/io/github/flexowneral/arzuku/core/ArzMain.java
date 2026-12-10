package io.github.flexowneral.arzuku.core;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import static io.github.flexowneral.arzuku.core.Wire.*;

public final class ArzMain {
    public static void main(String[] args) {
        try { System.exit(run(args)); }
        catch (Exception e) { System.err.println("arz: " + e.getMessage()); System.exit(125); }
    }
    private static int run(String[] args) throws Exception {
        if (args.length==0) throw new IllegalArgumentException("Use the installed arz wrapper");
        String mode=args[0];
        if (mode.equals("--help")) {
            System.out.println("Usage: arz | arz -c 'shell command' | arz -- program [args...] | arz doctor | arz setup");
            return 0;
        }
        if (mode.equals("--version")) { System.out.println("arz 0.1.0"); return 0; }
        String config=System.getenv("ARZUKU_CONFIG");
        String key=new String(Files.readAllBytes(new File(config,"token").toPath()),StandardCharsets.US_ASCII).trim();
        if (mode.equals("doctor")) { System.out.println("ARZuku connected: " + Client.cliStatus(key)); return 0; }
        String cmd;
        if (mode.equals("-c") && args.length==2) cmd=args[1];
        else if (mode.equals("--") && args.length>1) {
            StringBuilder sb=new StringBuilder();
            for(int i=1;i<args.length;i++) {
                if(i>1) sb.append(' ');
                sb.append('\'').append(args[i].replace("'","'\\''")).append('\'');
            }
            cmd=sb.toString();
        } else if (mode.equals("interactive")) cmd="";
        else throw new IllegalArgumentException("See arz --help");
        return Client.run(PORT,key,cmd,System.in,System.out,System.err);
    }
    private ArzMain() {}
}
