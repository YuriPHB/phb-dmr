// SPDX-License-Identifier: GPL-3.0-only
package br.com.yuriphb.dmr.core;

import java.util.Arrays;

/** YuriPHB LAN audio protocol, not DMR. PCM 8 kHz / 16-bit little endian. */
public final class LanFrame {
    public static final int HELLO=1, ACK=2, AUDIO=3, END=4, MAX_PCM=320;
    private static final byte[] MAGIC={'Y','P','L','1'};
    public final int type, sequence;
    private final byte[] payload;
    private LanFrame(int type,int sequence,byte[] data){this.type=type;this.sequence=sequence;this.payload=data;}
    public byte[] payload(){return payload.clone();}
    public static byte[] encode(int type,int sequence,byte[] pcm){
        if(pcm==null)throw new IllegalArgumentException("payload");
        if(type==AUDIO){if(pcm.length<2||pcm.length>MAX_PCM||pcm.length%2!=0)throw new IllegalArgumentException("PCM");}
        else if(type<HELLO||type>END||pcm.length!=0)throw new IllegalArgumentException("type");
        byte[] wire=new byte[7+pcm.length];
        System.arraycopy(MAGIC,0,wire,0,4);wire[4]=(byte)type;wire[5]=(byte)(sequence>>>8);wire[6]=(byte)sequence;
        System.arraycopy(pcm,0,wire,7,pcm.length);return wire;
    }
    public static LanFrame decode(byte[] data,int length){
        if(data==null||length<7||length>7+MAX_PCM||length>data.length)throw new IllegalArgumentException("length");
        for(int i=0;i<4;i++)if(data[i]!=MAGIC[i])throw new IllegalArgumentException("magic");
        int t=data[4]&255, seq=((data[5]&255)<<8)|(data[6]&255);
        byte[] pcm=Arrays.copyOfRange(data,7,length);
        encode(t,seq,pcm); // validates length and type
        return new LanFrame(t,seq,pcm);
    }
    public static int ipv4(String s){
        if(s==null)throw new IllegalArgumentException("IP");
        String[] parts=s.trim().split("\\.",-1);
        if(parts.length!=4)throw new IllegalArgumentException("Use IPv4 numérico");
        int n=0;
        for(String p:parts){if(!p.matches("[0-9]{1,3}"))throw new IllegalArgumentException("IPv4");int x=Integer.parseInt(p);if(x>255)throw new IllegalArgumentException("IPv4");n=(n<<8)|x;}
        return n;
    }
    public static boolean privateAddress(int n){return (n&0xff000000)==0x0a000000||(n&0xfff00000)==0xac100000||(n&0xffff0000)==0xc0a80000;}
    /** Unicast IPv4 on an explicitly selected local interface (not a private-address class test). */
    public static boolean usableAddress(int n){int first=n>>>24;return first>0&&first<224&&first!=127;}
    public static boolean sameSubnet(int first,int second,int prefix){
        if(prefix<=0||prefix>30)return false;
        int mask=-1<<(32-prefix);
        // Excludes subnet and broadcast addresses.
        int a=first&~mask,b=second&~mask;
        return first!=second&&a!=0&&a!=~mask&&b!=0&&b!=~mask&&(first&mask)==(second&mask)&&usableAddress(first)&&usableAddress(second);
    }
}

