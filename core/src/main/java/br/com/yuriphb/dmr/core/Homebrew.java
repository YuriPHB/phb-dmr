// SPDX-License-Identifier: GPL-3.0-only
package br.com.yuriphb.dmr.core;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
/** Independent wire-format utilities; not a complete terminal or RF stack. */
public final class Homebrew {
    private Homebrew() {}
    private static byte[] prefix(String s,int id,int payload) { return ByteBuffer.allocate(s.length()+4+payload).put(s.getBytes(StandardCharsets.US_ASCII)).putInt(id).array(); }
    public static byte[] login(int id) { return prefix("RPTL",id,0); }
    public static byte[] ping(int id) { return prefix("RPTPING",id,0); }
    public static byte[] auth(int id,byte[] salt,byte[] password) {
        if(salt.length!=4) throw new IllegalArgumentException("Salt must have 4 bytes");
        try { MessageDigest hash=MessageDigest.getInstance("SHA-256"); hash.update(salt); byte[] result=hash.digest(password); byte[] out=prefix("RPTK",id,32); System.arraycopy(result,0,out,8,32); Arrays.fill(result,(byte)0); return out; }
        catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException(e);}
    }
    private static boolean starts(byte[] packet,String tag) { byte[] expected=tag.getBytes(StandardCharsets.US_ASCII); if(packet.length<expected.length)return false; for(int i=0;i<expected.length;i++)if(packet[i]!=expected[i])return false; return true; }
    public static byte[] challenge(byte[] packet) { if(packet.length!=10||!starts(packet,"RPTACK"))throw new IllegalArgumentException("Invalid challenge"); return Arrays.copyOfRange(packet,6,10); }
    private static int u24(byte[] p,int o){return ((p[o]&255)<<16)|((p[o+1]&255)<<8)|(p[o+2]&255);}
    public static Frame parse(byte[] p) {
        if(p.length!=55||!starts(p,"DMRD"))throw new IllegalArgumentException("Invalid DMRD length or signature");
        return new Frame(p[4]&255,u24(p,5),u24(p,8),ByteBuffer.wrap(p,11,4).getInt(),p[15]&255,ByteBuffer.wrap(p,16,4).getInt(),Arrays.copyOfRange(p,20,53));
    }
    public static final class Frame {
        public final int sequence,source,destination,peer,flags,stream; private final byte[] burst;
        Frame(int sequence,int source,int destination,int peer,int flags,int stream,byte[] burst){this.sequence=sequence;this.source=source;this.destination=destination;this.peer=peer;this.flags=flags;this.stream=stream;this.burst=burst;}
        public byte[] burst(){return burst.clone();}
    }
}
