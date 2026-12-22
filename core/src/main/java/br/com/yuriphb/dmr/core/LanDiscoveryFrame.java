// SPDX-License-Identifier: GPL-3.0-only
package br.com.yuriphb.dmr.core;

import java.util.*;

/** Local IPv4 UDP discovery. The source address, never a claimed payload address, identifies a candidate. */
public final class LanDiscoveryFrame {
    public static final int PORT=43791, SIZE=6;
    public static final long TTL_MS=7500;
    private static final int MAX_PEERS=16;
    private LanDiscoveryFrame(){}
    public static boolean validAudioPort(int p){return p>=1024&&p<=65535&&p!=PORT;}
    public static byte[] encode(int audioPort){
        if(!validAudioPort(audioPort))throw new IllegalArgumentException("Audio port");
        return new byte[]{'Y','P','D','1',(byte)(audioPort>>>8),(byte)audioPort};
    }
    public static int decode(byte[] raw,int length){
        if(raw==null||length!=SIZE||raw.length<length||raw[0]!='Y'||raw[1]!='P'||raw[2]!='D'||raw[3]!='1')throw new IllegalArgumentException("Discovery frame");
        int p=((raw[4]&255)<<8)|(raw[5]&255);
        if(!validAudioPort(p))throw new IllegalArgumentException("Audio port");return p;
    }
    public static int broadcast(int ip,int prefix){
        if(prefix<=0||prefix>30||!LanFrame.usableAddress(ip))throw new IllegalArgumentException("Invalid local Wi-Fi subnet");
        int mask=-1<<(32-prefix),net=ip&mask,broadcast=net|~mask;
        if(ip==net||ip==broadcast||!LanFrame.usableAddress(net)||!LanFrame.usableAddress(broadcast))throw new IllegalArgumentException("Invalid local subnet");
        return broadcast;
    }
    public static String ipString(int n){return (n>>>24)+"."+((n>>>16)&255)+"."+((n>>>8)&255)+"."+(n&255);}
    public static final class Peer{
        public final String ip;public final int port;
        Peer(int address,int port){this.ip=ipString(address);this.port=port;}
        @Override public String toString(){return ip+":"+port;}
        @Override public boolean equals(Object other){return other instanceof Peer&&toString().equals(other.toString());}
        @Override public int hashCode(){return toString().hashCode();}
    }
    private static final class Seen {final int port;final long at;Seen(int port,long at){this.port=port;this.at=at;}}
    public static final class Directory{
        private final int local,prefix;
        private final TreeMap<Integer,Seen> peers=new TreeMap<>();
        public Directory(int local,int prefix){broadcast(local,prefix);this.local=local;this.prefix=prefix;}
        public boolean observe(int source,int port,long now){
            if(!validAudioPort(port)||!LanFrame.sameSubnet(local,source,prefix))return false;
            expire(now);
            if(!peers.containsKey(source)&&peers.size()>=MAX_PEERS)return false;
            Seen previous=peers.put(source,new Seen(port,now));return previous==null||previous.port!=port;
        }
        public void expire(long now){Iterator<Map.Entry<Integer,Seen>> i=peers.entrySet().iterator();while(i.hasNext())if(now-i.next().getValue().at>=TTL_MS)i.remove();}
        public List<Peer> snapshot(long now){expire(now);List<Peer> out=new ArrayList<>();for(Map.Entry<Integer,Seen> e:peers.entrySet())out.add(new Peer(e.getKey(),e.getValue().port));return out;}
    }
}

