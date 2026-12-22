// SPDX-License-Identifier: GPL-3.0-only
package br.com.yuriphb.dmr;

import android.os.SystemClock;
import br.com.yuriphb.dmr.core.LanFrame;
import br.com.yuriphb.dmr.core.LanDiscoveryFrame;
import java.net.*;
import java.util.*;
import java.io.IOException;

/** Announces only the LAN audio port and discovers candidates. No voice, names or credentials in discovery. */
final class LanDiscovery implements AutoCloseable {
    interface Events { void update(List<LanDiscoveryFrame.Peer> peers,String status); }
    private final DatagramSocket socket;
    private final InetAddress destination, gateway;
    private final LanDiscoveryFrame.Directory directory;
    final String localIp;
    final int prefix;
    private final Events events;
    private volatile int port;
    private volatile boolean running=true;
    private final Thread worker;
    LanDiscovery(String localIp,int prefix,int port,String gatewayIp,Events events)throws Exception{
        this.localIp=localIp;this.prefix=prefix;this.events=events;
        int src=LanFrame.ipv4(localIp);directory=new LanDiscoveryFrame.Directory(src,prefix);
        destination=InetAddress.getByName(LanDiscoveryFrame.ipString(LanDiscoveryFrame.broadcast(src,prefix)));
        gateway=gatewayIp.isEmpty()?null:InetAddress.getByName(gatewayIp);
        setPort(port);
        DatagramSocket s=new DatagramSocket(null);
        try{s.setBroadcast(true);s.bind(new InetSocketAddress(LanDiscoveryFrame.PORT));s.setSoTimeout(300);}
        catch(Exception e){s.close();throw e;}
        socket=s;worker=new Thread(this::run,"YuriPHB-discovery");worker.start();
    }
    void setPort(int p){if(!LanDiscoveryFrame.validAudioPort(p))throw new IllegalArgumentException("Audio port");port=p;}
    private void run(){
        List<LanDiscoveryFrame.Peer> previous=Collections.emptyList();
        long lastHello=Long.MIN_VALUE/2;byte[] buf=new byte[LanDiscoveryFrame.SIZE+1];
        try{
            events.update(previous,"Buscando rádios...");
            while(running){
                long now=SystemClock.elapsedRealtime();
                if(now-lastHello>=1800){
                    byte[] data=LanDiscoveryFrame.encode(port);
                    try{socket.send(new DatagramPacket(data,data.length,destination,LanDiscoveryFrame.PORT));}catch(IOException ignored){}
                    // Unicast to the AP gateway also works when the firmware filters broadcasts.
                    if(gateway!=null)try{socket.send(new DatagramPacket(data,data.length,gateway,LanDiscoveryFrame.PORT));}catch(IOException ignored){}
                    for(LanDiscoveryFrame.Peer p:directory.snapshot(now))try{socket.send(new DatagramPacket(data,data.length,InetAddress.getByName(p.ip),LanDiscoveryFrame.PORT));}catch(IOException ignored){}
                    lastHello=now;
                }
                DatagramPacket packet=new DatagramPacket(buf,buf.length);
                try{
                    socket.receive(packet);
                    if(packet.getAddress() instanceof Inet4Address&&packet.getPort()==LanDiscoveryFrame.PORT){
                        try{int peerPort=LanDiscoveryFrame.decode(packet.getData(),packet.getLength());
                            if(directory.observe(LanFrame.ipv4(packet.getAddress().getHostAddress()),peerPort,SystemClock.elapsedRealtime())){
                                byte[] reply=LanDiscoveryFrame.encode(port);
                                try{socket.send(new DatagramPacket(reply,reply.length,packet.getAddress(),LanDiscoveryFrame.PORT));}catch(IOException ignored){}
                            }}
                        catch(IllegalArgumentException ignored){}
                    }
                }catch(SocketTimeoutException ignored){}
                List<LanDiscoveryFrame.Peer> next=directory.snapshot(SystemClock.elapsedRealtime());
                if(!next.equals(previous)){previous=next;events.update(next,next.isEmpty()?"Buscando rádios...":next.size()+" rádio(s) encontrados");}
            }
        }catch(IOException e){if(running)events.update(Collections.emptyList(),"Busca interrompida; confira Wi-Fi.");}
        finally{running=false;socket.close();}
    }
    boolean isRunning(){return running;}
    @Override public void close(){running=false;socket.close();worker.interrupt();}
}

