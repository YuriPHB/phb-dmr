// SPDX-License-Identifier: GPL-3.0-only
package br.com.yuriphb.dmr.core;

import java.io.IOException;
import java.net.*;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ArrayBlockingQueue;

/** Open DMR Terminal control and group AMBE+2 voice; no RF emulation. */
public final class BmSession implements AutoCloseable {
    public interface Events {
        void status(String state);
        void traffic(int source,int destination,boolean group);
        default void traffic(int source,int destination,boolean group,String callsign){traffic(source,destination,group);}
        default void trafficUpdated(int source,int destination,boolean group,String callsign){traffic(source,destination,group,callsign);}
        default void trafficEnded(){}
        default void headerSeen(int type,boolean recognized){}
        default void sequenceGap(int missing){}
        default void duplicateVoice(){}
        default void ready(boolean online){}
        default void subscription(boolean confirmed){}
        default void voice(byte[] ambe27){}
        default void txState(boolean sending){}
        default void txPacket(){}
        default void txFinished(int privateId,int packets){}
        default void echoVoice(int privateId){}
        default void rejectedHeader(){}
        default void ended(){}
        /** True only for transient transport failures, never for explicit rejection or close. */
        default void ended(boolean retryable){ended();}
    }
    private final Profile profile;
    private final Events events;
    private final byte[] password;
    private final int handshakeMs,firstPongMs;
    private volatile boolean closed;
    private Thread worker;
    private int sequence,realtimeSequence;
    private volatile boolean voiceReady,rxBusy,txWanted;
    private final ArrayBlockingQueue<byte[]> txQueue=new ArrayBlockingQueue<>(5);
    private int txPrivateId;private boolean txEcho;
    private volatile boolean wireTx;
    public synchronized boolean beginTx(){return beginTx(0);}
    /** Explicit private echo only, never a group call to a parrot number. */
    public synchronized boolean beginTx(int privateId){
        if(privateId!=0&&privateId!=9990&&privateId!=724997)return false;
        return arm(privateId,privateId!=0);
    }
    /** A separate explicitly selected personal destination, never implicit or an echo ID. */
    public synchronized boolean beginPrivate(int id){
        if(id<1000000||id>9999999||id==profile.id)return false;
        return arm(id,false);
    }
    private boolean arm(int privateId,boolean echo){
        if(privateId==0&&(profile.talkgroup==9990||profile.talkgroup==724997))return false;
        if(closed||!voiceReady||rxBusy||txWanted||wireTx)return false;
        txPrivateId=privateId;txEcho=echo;txQueue.clear();txWanted=true;return true;
    }
    public synchronized boolean offerVoice(byte[] bytes){
        if(!txWanted||!voiceReady||closed||bytes==null||bytes.length!=27)return false;
        if(!txQueue.offer(bytes.clone())){txQueue.poll();return txQueue.offer(bytes.clone());}return true;
    }
    public synchronized void endTx(){txWanted=false;txQueue.clear();}
    public boolean canTx(){return voiceReady&&!rxBusy&&!closed&&!txWanted&&!wireTx;}
    private void subscribe(boolean value){voiceReady=value;if(!value)endTx();events.subscription(value);}
    private void realtime(DatagramSocket s,int type,byte[] payload)throws IOException{
        byte[] data=Odtp.encode(type,realtimeSequence++,1,payload);s.send(new DatagramPacket(data,data.length));
    }
    public BmSession(Profile p,byte[] secret,Events e){this(p,secret,e,10000,15000);}
    BmSession(Profile p,byte[] secret,Events e,int handshakeMs,int firstPongMs){
        if(p.id<1000000||p.id>9999999)throw new IllegalArgumentException("ID de 7 dígitos");
        if(secret==null||secret.length<1||secret.length>20)throw new IllegalArgumentException("Senha de 1 a 20 caracteres");
        profile=p;password=secret.clone();events=e;
        this.handshakeMs=handshakeMs;this.firstPongMs=firstPongMs;
    }
    public synchronized void start(){
        if(worker!=null||closed)throw new IllegalStateException();
        worker=new Thread(this::run,"DMR-ODTP");worker.start();
    }
    private void status(String s){if(!closed)events.status(s);}
    private void send(DatagramSocket s,int type,byte[] payload)throws IOException{
        byte[] bytes=Odtp.encode(type,sequence++,payload);
        try{s.send(new DatagramPacket(bytes,bytes.length));}
        finally{if(type==Odtp.AUTH)Arrays.fill(bytes,(byte)0);}
    }
    private InetAddress resolve()throws UnknownHostException{
        InetAddress[] addresses=InetAddress.getAllByName(profile.host);
        for(InetAddress a:addresses)if(a instanceof Inet4Address)return a;
        if(addresses.length>0)return addresses[0];
        throw new UnknownHostException();
    }
    private static long ms(int n){return TimeUnit.MILLISECONDS.toNanos(n);}
    private static String failure(Odtp.Packet packet){
        // Report text is untrusted and may include account data. Log type/size only.
        if(packet.type==Odtp.CLOSE)return "CLOSE";
        if(packet.type==Odtp.FAILURE&&packet.data.length==4)
            return String.format(Locale.ROOT,"0x0929 código 0x%08X",Odtp.le(packet.data).getInt());
        return String.format(Locale.ROOT,"0x%04X (%d bytes)",packet.type,packet.data.length);
    }
    private void run(){
        String step="DNS";boolean established=false,retryable=false;
        try(DatagramSocket s=new DatagramSocket()){
            boolean announced=false,transmitting=false;
            try{
                if(closed)return;
                status("ODTP: resolvendo master");
                InetAddress master=resolve();
                if(closed)return;
                status("DNS OK ("+(master instanceof Inet4Address?"IPv4":"IPv6")+")");
                step="UDP";s.connect(master,profile.port);s.setSoTimeout(20);
                byte[] identity=Odtp.identity(profile.id);
                byte[] buffer=new byte[65507];
                DatagramPacket datagram=new DatagramPacket(buffer,buffer.length);
                boolean proofSent=false,subscribed=false,tgPending=false;
                long deadline=System.nanoTime()+ms(handshakeMs),nextPing=0,lastAlive=0,tgDeadline=0;
                long lastTraffic=0,lastTx=0,txStart=0,echoUntil=0;
                int prevSource=-1,prevDest=-1,sentBursts=0,expectedEcho=0;String prevCall="";
                boolean wrongCall=false,privateRx=false,echoReported=false,echoRx=false;
                int lastRxSeq=0;boolean rxSequence=false;
                step="desafio ODTP";status("ODTP: aguardando desafio");
                while(!closed){
                    long now=System.nanoTime();
                    if(!established&&now>=deadline)throw new SocketTimeoutException();
                    if(established&&now-lastAlive>ms(25000))throw new SocketTimeoutException();
                    if(now>=nextPing){
                        send(s,Odtp.KEEPALIVE,identity);announced=true;nextPing=now+ms(5000);
                    }
                    if((rxBusy||wrongCall)&&now-lastTraffic>ms(2000)){rxBusy=false;wrongCall=false;prevSource=-1;prevDest=-1;rxSequence=false;privateRx=false;echoRx=false;events.trafficEnded();}
                    synchronized(this){
                        if(transmitting&&(!txWanted||!voiceReady||rxBusy||now-lastTx>ms(500)||now-txStart>ms(60000))){
                            realtime(s,Odtp.TERMINATOR,new byte[0]);
                            if(txEcho&&sentBursts>0){expectedEcho=txPrivateId;echoUntil=now+ms(15000);echoReported=false;}
                            else{expectedEcho=0;echoUntil=0;}
                            events.txFinished(txEcho?txPrivateId:0,sentBursts);
                            transmitting=false;wireTx=false;endTx();events.txState(false);
                        }
                        if(txWanted&&voiceReady&&!rxBusy){
                            byte[] voice=txQueue.poll();
                            if(voice!=null){
                                if(!transmitting){realtime(s,Odtp.SUPER_HEADER,Odtp.superHeader(profile,txPrivateId));realtime(s,Odtp.VOICE_START,Odtp.voiceStart(profile,txPrivateId));transmitting=true;wireTx=true;txStart=now;sentBursts=0;expectedEcho=0;echoUntil=0;events.txState(true);}
                                realtime(s,Odtp.VOICE,voice);sentBursts++;events.txPacket();lastTx=now;
                            }
                        }
                    }
                    if(tgPending&&now>=tgDeadline){
                        tgPending=false;subscribe(false);status("BM conectado; TG sem confirmação");
                    }
                    try{datagram.setLength(buffer.length);s.receive(datagram);}
                    catch(SocketTimeoutException ignored){continue;}
                    final Odtp.Packet response;
                    try{response=Odtp.decode(buffer,datagram.getLength());}
                    catch(IllegalArgumentException invalid){continue;}
                    if(response.type==Odtp.CLOSE){
                        status("ODTP recusado/encerrado: "+step+" (CLOSE)");return;
                    }
                    if(response.type==Odtp.FAILURE||response.type==Odtp.REPORT){
                        if(tgPending&&established){
                            tgPending=false;subscribe(false);status("BM conectado; TG recusado ("+failure(response)+")");continue;
                        }
                        if(!established){status("ODTP recusado: "+step+" ("+failure(response)+")");return;}
                        status("BM: aviso do master ("+failure(response)+")");continue;
                    }
                    if(response.type==Odtp.CHALLENGE){
                        if(established){if(transmitting){realtime(s,Odtp.TERMINATOR,new byte[0]);transmitting=false;wireTx=false;events.txState(false);}subscribe(false);rxBusy=false;privateRx=false;echoRx=false;expectedEcho=0;echoUntil=0;events.trafficEnded();established=false;events.ready(false);tgPending=false;subscribed=false;proofSent=false;deadline=now+ms(firstPongMs);}
                        final byte[] proof;
                        try{proof=Odtp.proof(response.data,password);}
                        catch(IllegalArgumentException ex){status("ODTP: desafio inválido");return;}
                        step="autenticação ODTP";status("ODTP: autenticando senha");
                        try{send(s,Odtp.AUTH,proof);}finally{Arrays.fill(proof,(byte)0);}
                        if(!proofSent){proofSent=true;deadline=System.nanoTime()+ms(firstPongMs);}
                        continue;
                    }
                    if(response.type==Odtp.KEEPALIVE&&proofSent){
                        lastAlive=System.nanoTime();
                        if(!established){
                            established=true;events.ready(true);step="keepalive ODTP";
                            status("BM conectado; inscrevendo TG");
                            send(s,Odtp.CONFIG,Odtp.config());
                            send(s,Odtp.SUBSCRIBE,Odtp.subscription(profile.talkgroup));
                            tgPending=true;tgDeadline=lastAlive+ms(firstPongMs);
                        }
                    }else if(established&&response.type==Odtp.CONFIG){
                        events.headerSeen(Odtp.CONFIG,response.data.length==0||Arrays.equals(response.data,Odtp.config()));
                    }else if(established&&response.type==Odtp.SUBSCRIBE&&tgPending){
                        if(response.data.length==0||Arrays.equals(response.data,Odtp.subscription(profile.talkgroup))){
                            subscribed=true;tgPending=false;subscribe(true);status("BM conectado; TG "+profile.talkgroup+" inscrito");
                        }
                    }else if(established&&response.type==Odtp.TERMINATOR&&!transmitting){
                        prevSource=-1;prevDest=-1;rxBusy=false;wrongCall=false;rxSequence=false;privateRx=false;echoRx=false;events.trafficEnded();
                     }else if(established&&(response.type==Odtp.SUPER_HEADER||response.type==Odtp.VOICE_START)&&!transmitting){
                        int[] ids=null;String call="";
                        if(response.type==Odtp.SUPER_HEADER&&response.data.length>=12){
                            ByteBuffer b=Odtp.le(response.data);ids=new int[]{b.getInt(),b.getInt(),b.getInt()};
                            call=Odtp.sourceCallsign(response.data);
                        }else if(response.type==Odtp.VOICE_START)ids=Odtp.voiceIdentity(response.data);
                        events.headerSeen(response.type,ids!=null);
                        if(ids==null){events.rejectedHeader();continue;}
                        int kind=ids[0],src=ids[1],dst=ids[2];
                        boolean addressedPrivate=kind==5&&dst==profile.id;
                        boolean possibleEcho=addressedPrivate&&expectedEcho!=0&&now<=echoUntil&&(src==expectedEcho||src==profile.id);
                        wrongCall=!(src>0&&src<=16777215&&((kind==7&&dst==profile.talkgroup)||addressedPrivate))
                            ||(src==profile.id&&!possibleEcho);
                        if(wrongCall){events.rejectedHeader();lastTraffic=now;rxBusy=false;rxSequence=false;privateRx=false;echoRx=false;events.trafficEnded();continue;}
                        privateRx=addressedPrivate;echoRx=possibleEcho;
                        if(kind==7&&!subscribed){tgPending=false;subscribed=true;subscribe(true);status("BM conectado; TG "+dst+" RX");}
                        if(rxBusy&&prevSource==0&&prevDest==dst&&kind==7){
                            events.trafficUpdated(src,dst,true,call);prevSource=src;prevCall=call;
                        }else if(src!=prevSource||dst!=prevDest||!rxBusy){
                            events.trafficEnded();events.traffic(src,dst,kind==7,call);prevSource=src;prevDest=dst;prevCall=call;rxSequence=false;
                        }else if(!call.isEmpty()&&!call.equals(prevCall)){
                            prevCall=call;events.trafficUpdated(src,dst,kind==7,call);
                        }
                        rxBusy=true;lastTraffic=now;endTx();
                    }else if(established&&response.type==Odtp.VOICE&&response.data.length==27&&!transmitting&&(subscribed||privateRx)&&!wrongCall){
                        // A subscribed terminal may receive late entry audio before a super header.
                        if(!rxBusy){events.traffic(0,profile.talkgroup,true,"");prevSource=0;prevDest=profile.talkgroup;prevCall="";rxBusy=true;rxSequence=false;}
                        if(response.flags==1&&rxSequence){
                            int delta=response.seq-lastRxSeq;if(delta<=0){events.duplicateVoice();continue;}
                            if(delta>1&&delta<=1000)events.sequenceGap(delta-1);
                        }
                        if(response.flags==1){lastRxSeq=response.seq;rxSequence=true;}
                        lastTraffic=now;endTx();events.voice(response.data);
                        if(echoRx&&!echoReported&&now<=echoUntil){echoReported=true;events.echoVoice(expectedEcho);}
                    }
                }
            }finally{if(transmitting)try{realtime(s,Odtp.TERMINATOR,new byte[0]);}catch(Exception ignored){} if(announced)try{send(s,Odtp.CLOSE,new byte[0]);}catch(Exception ignored){}}
        }catch(Exception e){
            if(!closed){
                retryable=e instanceof IOException;
                if(e instanceof SocketTimeoutException)status("Sem resposta: "+step+(established?" (sessão perdida)":""));
                else if(e instanceof UnknownHostException)status("DNS: servidor não resolvido");
                else if(e instanceof PortUnreachableException)status("UDP: porta ODTP indisponível");
                else if(e instanceof SecurityException)status("Android: acesso à rede negado");
                else status("Falha: "+step+" ("+e.getClass().getSimpleName()+")");
            }
        }finally{
            subscribe(false);rxBusy=false;events.txState(false);events.trafficEnded();Arrays.fill(password,(byte)0);events.ready(false);events.ended(retryable&&!closed);
        }
    }
    @Override public synchronized void close(){closed=true;endTx();if(worker==null)Arrays.fill(password,(byte)0);}
}
