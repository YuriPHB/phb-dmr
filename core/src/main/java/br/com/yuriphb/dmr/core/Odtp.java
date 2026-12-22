// SPDX-License-Identifier: GPL-3.0-only
package br.com.yuriphb.dmr.core;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;

/** Open DMR Terminal/REWIND01 wire framing. Control and mode-33 AMBE+2 voice. */
public final class Odtp {
    private Odtp() {}
    public static final int PORT=54006, HEADER=18;
    static final int KEEPALIVE=0, CLOSE=1, CHALLENGE=2, AUTH=3,
        REPORT=0x0100, CONFIG=0x0900, SUBSCRIBE=0x0901, VOICE_START=0x0911, TERMINATOR=0x0912, VOICE=0x0920, SUPER_HEADER=0x0928, FAILURE=0x0929;
    private static final byte[] MAGIC="REWIND01".getBytes(StandardCharsets.US_ASCII);
    static ByteBuffer le(int n){return ByteBuffer.allocate(n).order(ByteOrder.LITTLE_ENDIAN);}
    static ByteBuffer le(byte[] b){return ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN);}
    static byte[] encode(int type,int seq,byte[] payload){
        return encode(type,seq,0,payload);
    }
    static byte[] encode(int type,int seq,int flags,byte[] payload){
        if(type<0||type>65535||payload.length>65507-HEADER)throw new IllegalArgumentException("ODTP length/type");
        return le(HEADER+payload.length).put(MAGIC).putShort((short)type).putShort((short)flags)
            .putInt(seq).putShort((short)payload.length).put(payload).array();
    }
    static Packet decode(byte[] raw,int length){
        if(length<HEADER||length>raw.length)throw new IllegalArgumentException("short ODTP packet");
        for(int i=0;i<MAGIC.length;i++)if(raw[i]!=MAGIC[i])throw new IllegalArgumentException("ODTP signature");
        ByteBuffer b=le(raw);b.position(8);
        int type=b.getShort()&65535,flags=b.getShort()&65535,seq=b.getInt(),size=b.getShort()&65535;
        if(size!=length-HEADER)throw new IllegalArgumentException("ODTP payload length");
        return new Packet(type,flags,seq,Arrays.copyOfRange(raw,HEADER,length));
    }
    static byte[] identity(int id){
        byte[] label="YuriPHB DMR beta".getBytes(StandardCharsets.US_ASCII);
        return le(6+label.length).putInt(id).put((byte)0x21).put(label).put((byte)0).array();
    }
    static byte[] proof(byte[] challenge,byte[] secret){
        if(challenge.length==0||challenge.length>512)throw new IllegalArgumentException("ODTP challenge length");
        try{MessageDigest md=MessageDigest.getInstance("SHA-256");md.update(challenge);return md.digest(secret);}
        catch(NoSuchAlgorithmException e){throw new IllegalStateException("SHA-256",e);}
    }
    static byte[] subscription(int tg){return le(8).putInt(7).putInt(tg).array();}
    static byte[] config(){return le(4).putInt(1).array();}
    static byte[] superHeader(Profile p){
        return superHeader(p,0);
    }
    static byte[] superHeader(Profile p,int privateId){
        byte[] out=le(32).putInt(privateId==0?7:5).putInt(p.id).putInt(privateId==0?p.talkgroup:privateId).array();
        byte[] call=p.callsign.getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(call,0,out,12,Math.min(10,call.length));return out;
    }
    // Group Voice Channel User LC, 9 data bytes + RS(12,9) parity over GF(256).
    static byte[] voiceStart(Profile p){
        return voiceStart(p,0);
    }
    static byte[] voiceStart(Profile p,int privateId){
        int dest=privateId==0?p.talkgroup:privateId;
        byte[] out=new byte[12];out[0]=(byte)(privateId==0?0:3);
        out[3]=(byte)(dest>>16);out[4]=(byte)(dest>>8);out[5]=(byte)dest;
        out[6]=(byte)(p.id>>16);out[7]=(byte)(p.id>>8);out[8]=(byte)p.id;
        int a=0,b=0,c=0;
        for(int i=0;i<9;i++){int x=(out[i]&255)^c;c=b^gf(14,x);b=a^gf(56,x);a=gf(64,x);}
        out[9]=(byte)c;out[10]=(byte)b;out[11]=(byte)a;return out;
    }
    /** Strict voice LC fallback: accepts complete RS parity (unmasked or standard header mask). */
    static int[] voiceIdentity(byte[] data){
        if(data.length!=12)return null;
        int flco=data[0]&63;
        if((flco!=0&&flco!=3)||(data[0]&0x80)!=0||data[1]!=0)return null;
        int a=0,b=0,c=0;
        for(int i=0;i<9;i++){int x=(data[i]&255)^c;c=b^gf(14,x);b=a^gf(56,x);a=gf(64,x);}
        int mask=(data[9]&255)^c;
        if((mask!=0&&mask!=0x96)||((data[10]&255)^b)!=mask||((data[11]&255)^a)!=mask)return null;
        int dest=((data[3]&255)<<16)|((data[4]&255)<<8)|(data[5]&255);
        int src=((data[6]&255)<<16)|((data[7]&255)<<8)|(data[8]&255);
        return src>0&&dest>0?new int[]{flco==0?7:5,src,dest}:null;
    }
    private static int gf(int a,int b){int v=0;while(b!=0){if((b&1)!=0)v^=a;b>>>=1;a<<=1;if((a&256)!=0)a^=0x11d;}return v;}
    /** Super header carries two ten-byte callsign slots after type/source/destination. */
    static String sourceCallsign(byte[] payload){
        if(payload.length<22)return "";
        int end=12;while(end<22&&payload[end]!=0)end++;
        String value=new String(payload,12,end-12,StandardCharsets.US_ASCII).trim().toUpperCase(java.util.Locale.ROOT);
        return value.matches("[A-Z0-9/]{3,10}")?value:"";
    }
    static final class Packet{
        final int type,flags,seq;final byte[] data;
        Packet(int type,int flags,int seq,byte[] data){this.type=type;this.flags=flags;this.seq=seq;this.data=data;}
    }
}
