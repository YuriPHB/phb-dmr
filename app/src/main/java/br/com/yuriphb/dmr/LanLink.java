// SPDX-License-Identifier: GPL-3.0-only
package br.com.yuriphb.dmr;

import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.SystemClock;
import br.com.yuriphb.dmr.core.LanFrame;
import br.com.yuriphb.dmr.core.LanDiscoveryFrame;
import java.net.*;
import java.io.IOException;
import java.util.*;

/** Local half-duplex PCM. All voice is unicast to recently responding local peers. */
final class LanLink implements AutoCloseable {
    static final int RATE=8000, DEFAULT_PORT=43790;
    interface Listener {void update(String state);}
    private final DatagramSocket socket;
    private final int own,prefix,port;
    final String localIp;
    private final Listener listener;
    private final InetSocketAddress manual;
    private volatile boolean running=true, transmitting=false,endPending=false;
    private volatile long rxAt=-10000;private volatile String rxSpeaker="";private volatile boolean meter;private volatile int level=-60;
    boolean receiving(){return running&&!transmitting&&SystemClock.elapsedRealtime()-rxAt<500;}
    String speakerLabel(){return rxSpeaker;}
    void meter(boolean value){meter=value;if(!value)level=-60;}
    int level(){return level;}
    private volatile List<InetSocketAddress> candidates=Collections.emptyList(), ready=Collections.emptyList();
    private final Map<InetSocketAddress,Long> heard=new HashMap<>();
    private int sequence;
    private final Thread receiver;

    LanLink(String localIp,int prefix,String peerIp,int port,Listener listener) throws Exception {
        this.localIp=localIp;own=LanFrame.ipv4(localIp);this.prefix=prefix;this.port=port;
        LanDiscoveryFrame.broadcast(own,prefix);
        if(!LanDiscoveryFrame.validAudioPort(port))throw new IllegalArgumentException("Porta LAN inválida");
        if(!peerIp.isEmpty()&&!LanFrame.sameSubnet(own,LanFrame.ipv4(peerIp),prefix))
            throw new IllegalArgumentException("Outro rádio precisa estar na mesma sub-rede");
        manual=peerIp.isEmpty()?null:new InetSocketAddress(InetAddress.getByName(peerIp),port);
        this.listener=listener;
        DatagramSocket s=new DatagramSocket(null);
        try{s.bind(new InetSocketAddress(InetAddress.getByName(localIp),port));s.setSoTimeout(100);}
        catch(Exception e){s.close();throw e;}
        socket=s;receiver=new Thread(this::receive,"YuriPHB-LAN-RX");receiver.start();
    }
    boolean isRunning(){return running;}
    boolean isReady(){return running&&!ready.isEmpty();}
    void setPeers(List<LanDiscoveryFrame.Peer> peers){
        List<InetSocketAddress> out=new ArrayList<>();
        for(LanDiscoveryFrame.Peer p:peers){
            if(!LanFrame.sameSubnet(own,LanFrame.ipv4(p.ip),prefix))continue;
            if(manual==null||manual.getAddress().getHostAddress().equals(p.ip))
                out.add(new InetSocketAddress(p.ip,p.port));
        }
        candidates=out;
    }
    // UI thread only flips flags; all UDP sends are confined to workers.
    void setTransmitting(boolean on){if(!on&&transmitting)endPending=true;transmitting=on;}
    void audio(short[] samples,int n){
        if(!transmitting||!isReady()||n<=0)return;
        int count=Math.min(n,LanFrame.MAX_PCM/2);
        byte[] b=new byte[count*2];
        for(int i=0;i<count;i++){b[2*i]=(byte)samples[i];b[2*i+1]=(byte)(samples[i]>>8);}
        sendTo(ready,LanFrame.AUDIO,b);
    }
    private synchronized void sendTo(Collection<InetSocketAddress> targets,int type,byte[] data){
        if(!running)return;
        byte[] b=LanFrame.encode(type,sequence++,data);
        for(InetSocketAddress peer:targets)try{socket.send(new DatagramPacket(b,b.length,peer));}catch(IOException ignored){}
    }
    private boolean allowed(InetSocketAddress source){
        if(!(source.getAddress() instanceof Inet4Address)||!LanDiscoveryFrame.validAudioPort(source.getPort()))return false;
        if(!LanFrame.sameSubnet(own,LanFrame.ipv4(source.getAddress().getHostAddress()),prefix))return false;
        return manual==null||manual.getAddress().equals(source.getAddress());
    }
    private void receive(){
        AudioTrack audio=null;InetSocketAddress speaker=null;long lastHello=-10000,lastAudio=-10000,lastState=-10000;
        int prior=-1,measure=0;
        byte[] buffer=new byte[LanFrame.MAX_PCM+8];
        try{
            while(running){
                long now=SystemClock.elapsedRealtime();
                Iterator<Map.Entry<InetSocketAddress,Long>> it=heard.entrySet().iterator();
                while(it.hasNext())if(now-it.next().getValue()>6500)it.remove();
                ready=new ArrayList<>(heard.keySet());
                if(endPending){endPending=false;sendTo(ready,LanFrame.END,new byte[0]);}
                if(now-lastHello>=1500){
                    Set<InetSocketAddress> targets=new HashSet<>(candidates);targets.addAll(ready);if(manual!=null)targets.add(manual);
                    sendTo(targets,LanFrame.HELLO,new byte[0]);lastHello=now;
                }
                if(audio!=null&&(transmitting||now-lastAudio>500)){release(audio);audio=null;speaker=null;}
                int count=ready.size();
                if(now-lastState>=1500||count!=prior){
                    listener.update(count==0?"LAN: buscando rádios":"LAN: "+count+" rádio(s) online");lastState=now;prior=count;
                }
                DatagramPacket packet=new DatagramPacket(buffer,buffer.length);
                try{socket.receive(packet);}catch(SocketTimeoutException|PortUnreachableException ignored){continue;}
                InetSocketAddress source=(InetSocketAddress)packet.getSocketAddress();if(!allowed(source))continue;
                LanFrame f;try{f=LanFrame.decode(packet.getData(),packet.getLength());}catch(IllegalArgumentException ignored){continue;}
                if(f.type==LanFrame.HELLO||f.type==LanFrame.ACK){
                    if(!heard.containsKey(source)&&heard.size()>=16)continue;
                    heard.put(source,SystemClock.elapsedRealtime());
                    if(f.type==LanFrame.HELLO)sendTo(Collections.singletonList(source),LanFrame.ACK,new byte[0]);continue;
                }
                if(!heard.containsKey(source))continue;
                if(f.type==LanFrame.END){if(audio!=null&&source.equals(speaker)){release(audio);audio=null;speaker=null;rxAt=-10000;}continue;}
                if(f.type!=LanFrame.AUDIO||transmitting||(speaker!=null&&!speaker.equals(source)))continue;
                byte[] pcm=f.payload();
                try{
                    if(audio==null){
                        int min=AudioTrack.getMinBufferSize(RATE,AudioFormat.CHANNEL_OUT_MONO,AudioFormat.ENCODING_PCM_16BIT);
                        if(min<=0)throw new IllegalStateException("AudioTrack");
                        audio=new AudioTrack(AudioManager.STREAM_MUSIC,RATE,AudioFormat.CHANNEL_OUT_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(min,960),AudioTrack.MODE_STREAM);
                        if(audio.getState()!=AudioTrack.STATE_INITIALIZED)throw new IllegalStateException("AudioTrack");
                        audio.play();speaker=source;
                    }
                    if(audio.write(pcm,0,pcm.length)<0)throw new IllegalStateException("AudioTrack write");
                    lastAudio=SystemClock.elapsedRealtime();rxAt=lastAudio;rxSpeaker=source.getAddress().getHostAddress();
                    if(meter&&++measure%10==0){long sum=0;for(int j=0;j+1<pcm.length;j+=2){short x=(short)((pcm[j]&255)|(pcm[j+1]<<8));sum+=(long)x*x;}level=br.com.yuriphb.dmr.core.AudioLevel.dbfs(sum,pcm.length/2);}
                }catch(RuntimeException ex){if(audio!=null)release(audio);audio=null;speaker=null;listener.update("LAN: alto-falante indisponível");}
            }
        }catch(IOException e){if(running)listener.update("LAN interrompida: "+e.getClass().getSimpleName());}
        finally{if(audio!=null)release(audio);ready=Collections.emptyList();running=false;socket.close();}
    }
    private static void release(AudioTrack a){try{a.pause();a.flush();}catch(Exception ignored){}try{a.release();}catch(Exception ignored){}}
    @Override public void close(){running=false;socket.close();receiver.interrupt();}
}
