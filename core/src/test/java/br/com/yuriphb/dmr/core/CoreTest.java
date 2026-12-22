// SPDX-License-Identifier: GPL-3.0-only
package br.com.yuriphb.dmr.core;
import java.nio.ByteBuffer; import java.nio.charset.StandardCharsets; import java.util.Arrays;
public final class CoreTest {
    static int passed; static void check(boolean condition,String label){if(!condition)throw new AssertionError(label);passed++;System.out.println("PASS "+label);}
    static void rejects(Runnable r,String label){try{r.run();throw new AssertionError(label);}catch(IllegalArgumentException expected){passed++;System.out.println("PASS "+label);}}
    static String hex(byte[] p){StringBuilder s=new StringBuilder();for(byte b:p)s.append(String.format("%02x",b&255));return s.toString();}
    public static void main(String[] args) throws Exception {
        Profile p=new Profile("  py0abc ",7241234,"localhost",62031,724);check(p.callsign.equals("PY0ABC"),"normalize callsign");
        rejects(()->new Profile("x",1,"localhost",1,1),"reject callsign"); rejects(()->new Profile("PY0ABC",0,"localhost",1,1),"reject id"); rejects(()->new Profile("PY0ABC",1,"http://host",1,1),"reject URL"); rejects(()->new Profile("PY0ABC",1,"localhost",65536,1),"reject port"); rejects(()->new Profile("PY0ABC",1,"localhost",1,0),"reject TG");
        check(hex(Homebrew.login(0x01020304)).equals("5250544c01020304"),"login bytes");check(hex(Homebrew.ping(0x01020304)).equals("52505450494e4701020304"),"ping bytes");
        byte[] salt=Homebrew.challenge(new byte[]{82,80,84,65,67,75,1,2,3,4});check(Arrays.equals(salt,new byte[]{1,2,3,4}),"challenge extraction");
        byte[] auth=Homebrew.auth(0x01020304,salt,"test".getBytes(StandardCharsets.UTF_8));check(hex(auth).equals("5250544b01020304"+"a4eb377e8aa986f2d7967ed3e3e5a89275a6434a7e030070cdcce0f09ad7ee45"),"SHA-256 authentication vector");
        rejects(()->Homebrew.challenge(new byte[10]),"invalid challenge signature");rejects(()->Homebrew.auth(1,new byte[3],new byte[0]),"invalid salt length");
        byte[] packet=new byte[55];ByteBuffer b=ByteBuffer.wrap(packet);b.put("DMRD".getBytes(StandardCharsets.US_ASCII)).put((byte)255).put(new byte[]{1,2,3}).put(new byte[]{0,2,(byte)212}).putInt(7241234).put((byte)0x80).putInt(0x12345678);Homebrew.Frame f=Homebrew.parse(packet);check(f.source==66051&&f.destination==724&&f.sequence==255&&f.peer==7241234&&f.stream==0x12345678,"DMRD metadata");check(f.burst().length==33,"DMRD burst length");byte[] copy=f.burst();copy[0]=99;check(f.burst()[0]==0,"defensive copy"); rejects(()->Homebrew.parse(new byte[54]),"short frame rejected"); rejects(()->Homebrew.parse(new byte[55]),"wrong frame tag rejected");
        for(int i=0;i<16;i++){boolean a=(i&1)!=0,c=(i&2)!=0,u=(i&4)!=0,r=(i&8)!=0;check(TxGate.allowed(a,c,u,r)==(i==7),"TX gate combination "+i);}
        byte[] pcm=new byte[320]; pcm[0]=42; pcm[319]=99;
        byte[] audio=LanFrame.encode(LanFrame.AUDIO,65535,pcm); LanFrame local=LanFrame.decode(audio,audio.length);
        check(local.type==LanFrame.AUDIO&&local.sequence==65535&&Arrays.equals(local.payload(),pcm),"LAN PCM encode/decode");
        byte[] copied=local.payload(); copied[0]=0; check(local.payload()[0]==42,"LAN immutable payload");
        byte[] hello=LanFrame.encode(LanFrame.HELLO,7,new byte[0]); check(LanFrame.decode(hello,hello.length).type==LanFrame.HELLO,"LAN HELLO");
        rejects(()->LanFrame.encode(LanFrame.AUDIO,0,new byte[321]),"LAN oversize");
        rejects(()->LanFrame.encode(LanFrame.AUDIO,0,new byte[3]),"LAN odd PCM");
        rejects(()->LanFrame.encode(LanFrame.ACK,0,new byte[2]),"LAN invalid ACK payload");
        rejects(()->LanFrame.decode(new byte[7],7),"LAN invalid signature");
        rejects(()->LanFrame.decode(audio,audio.length+1),"LAN truncated packet");
        rejects(()->LanFrame.ipv4("192.168.1.999"),"LAN rejects invalid IPv4");
        rejects(()->LanFrame.ipv4("localhost"),"LAN rejects hostname");
        int a=LanFrame.ipv4("192.168.1.2"), z=LanFrame.ipv4("192.168.1.3");
        check(LanFrame.sameSubnet(a,z,24),"LAN private same subnet");
        check(!LanFrame.sameSubnet(a,a,24),"LAN rejects own address");
        check(!LanFrame.sameSubnet(a,LanFrame.ipv4("192.168.2.3"),24),"LAN rejects other subnet");
        check(LanFrame.sameSubnet(LanFrame.ipv4("8.8.8.1"),LanFrame.ipv4("8.8.8.2"),24),"LAN accepts public-address Wi-Fi subnet");
        check(!LanFrame.sameSubnet(LanFrame.ipv4("8.8.8.1"),LanFrame.ipv4("9.9.9.1"),24),"LAN rejects nonlocal public IP");
        check(!LanFrame.sameSubnet(LanFrame.ipv4("127.0.0.1"),LanFrame.ipv4("127.0.0.2"),24),"LAN excludes loopback");
        check(!LanFrame.sameSubnet(a,LanFrame.ipv4("192.168.1.255"),24),"LAN rejects broadcast");
        try(java.net.DatagramSocket left=new java.net.DatagramSocket(0,java.net.InetAddress.getLoopbackAddress());
            java.net.DatagramSocket right=new java.net.DatagramSocket(0,java.net.InetAddress.getLoopbackAddress())){
            left.setSoTimeout(2000);right.setSoTimeout(2000);
            java.net.InetAddress loop=java.net.InetAddress.getLoopbackAddress();
            left.send(new java.net.DatagramPacket(hello,hello.length,loop,right.getLocalPort()));
            java.net.DatagramPacket inbound=new java.net.DatagramPacket(new byte[400],400);right.receive(inbound);
            check(LanFrame.decode(inbound.getData(),inbound.getLength()).type==LanFrame.HELLO,"LAN loopback HELLO");
            byte[] ack=LanFrame.encode(LanFrame.ACK,9,new byte[0]);right.send(new java.net.DatagramPacket(ack,ack.length,loop,left.getLocalPort()));
            inbound.setLength(400);left.receive(inbound);
            check(LanFrame.decode(inbound.getData(),inbound.getLength()).type==LanFrame.ACK,"LAN loopback ACK");
            left.send(new java.net.DatagramPacket(audio,audio.length,loop,right.getLocalPort()));
            inbound.setLength(400);right.receive(inbound);
            check(Arrays.equals(LanFrame.decode(inbound.getData(),inbound.getLength()).payload(),pcm),"LAN loopback PCM");
        }
        testLab16();testPttControl();testOdtpWire();testBmSession(false);testBmSession(true);testDiscovery();testTls();testBmFailures();
        System.out.println("TOTAL "+passed+" PASSED");
    }

    private static void testLab16()throws Exception{
        check(AudioLevel.dbfs(0,160)==-60,"dBFS silence");
        check(AudioLevel.dbfs(1073741824L,1)==0,"dBFS full scale");
        check(AudioLevel.dbfs(268435456L,1)==-6,"dBFS half amplitude");
        Profile remote=new Profile("PU0BBB",1234568,"localhost",54006,724);
        byte[] lc=Odtp.voiceStart(remote);
        check(Arrays.equals(Odtp.voiceIdentity(lc),new int[]{7,1234568,724}),"validated LC source and TG");
        byte[] corrupt=lc.clone();corrupt[8]^=1;
        check(Odtp.voiceIdentity(corrupt)==null,"reject corrupt LC");
        check(Odtp.voiceIdentity(Arrays.copyOf(lc,9))==null,"reject truncated LC");
        byte[] masked=lc.clone();for(int i=9;i<12;i++)masked[i]^=(byte)0x96;
        check(Arrays.equals(Odtp.voiceIdentity(masked),new int[]{7,1234568,724}),"validated masked LC");
        check(Arrays.equals(Odtp.voiceIdentity(Odtp.voiceStart(remote,1234567)),new int[]{5,1234568,1234567}),"private LC fields");
        try(java.net.DatagramSocket master=new java.net.DatagramSocket(0,java.net.InetAddress.getLoopbackAddress())){
            master.setSoTimeout(4000);Profile own=new Profile("PU0AAA",1234567,"127.0.0.1",master.getLocalPort(),724);
            java.util.concurrent.CountDownLatch subscribed=new java.util.concurrent.CountDownLatch(1),unknown=new java.util.concurrent.CountDownLatch(1),
                identified=new java.util.concurrent.CountDownLatch(1),onlyLc=new java.util.concurrent.CountDownLatch(1),ended=new java.util.concurrent.CountDownLatch(1);
            java.util.concurrent.atomic.AtomicInteger source=new java.util.concurrent.atomic.AtomicInteger(-1);
            java.util.concurrent.atomic.AtomicInteger updates=new java.util.concurrent.atomic.AtomicInteger();
            BmSession s=new BmSession(own,"testonly".getBytes(StandardCharsets.US_ASCII),new BmSession.Events(){
                public void status(String state){}
                public void subscription(boolean ok){if(ok)subscribed.countDown();}
                public void traffic(int src,int dst,boolean group){source.set(src);if(src==remote.id)onlyLc.countDown();}
                public void trafficUpdated(int src,int dst,boolean group,String call){source.set(src);updates.incrementAndGet();if(src==remote.id)identified.countDown();}
                public void voice(byte[] ambe){if(source.get()==0)unknown.countDown();}
                public void trafficEnded(){if(source.get()==remote.id)ended.countDown();source.set(-1);}
            });
            try{
                check(!s.beginPrivate(remote.id),"offline personal call blocked");
                s.start();java.net.DatagramPacket req=receive(master);
                answer(master,req,wire(2,1,CHALLENGE));req=receive(master);answer(master,req,wire(0,2,EMPTY));
                req=receive(master);req=receive(master);answer(master,req,wire(0x0901,3,Odtp.subscription(724)));
                check(subscribed.await(2,java.util.concurrent.TimeUnit.SECONDS),"LAB16 subscribed");
                answer(master,req,wire(0x0920,4,new byte[27]));
                check(unknown.await(2,java.util.concurrent.TimeUnit.SECONDS),"late RX audio initially unknown");
                answer(master,req,wire(0x0911,5,lc));
                check(identified.await(2,java.util.concurrent.TimeUnit.SECONDS)&&updates.get()==1,"late LC enriches existing call");
                answer(master,req,wire(0x0912,6,EMPTY));check(ended.await(2,java.util.concurrent.TimeUnit.SECONDS),"late call terminates");
                answer(master,req,wire(0x0911,7,lc));
                check(onlyLc.await(2,java.util.concurrent.TimeUnit.SECONDS),"LC-only RX identifies caller");
                answer(master,req,wire(0x0912,8,EMPTY));
                long deadline=System.nanoTime()+java.util.concurrent.TimeUnit.SECONDS.toNanos(2);
                while(!s.canTx()&&System.nanoTime()<deadline)Thread.sleep(10);
                check(!s.beginPrivate(own.id)&&!s.beginPrivate(9990),"reject own and invalid private ID");
                check(s.beginPrivate(remote.id)&&s.offerVoice(new byte[27]),"explicit private call allowed");
                req=receive(master);Odtp.Packet frame=Odtp.decode(data(req),data(req).length);
                ByteBuffer h=Odtp.le(frame.data);check(frame.type==Odtp.SUPER_HEADER&&h.getInt()==5&&h.getInt()==own.id&&h.getInt()==remote.id,"private destination encoded");
                req=receive(master);req=receive(master);s.endTx();req=receive(master);check(type(req)==Odtp.TERMINATOR,"private release terminates");
            }finally{s.close();}
        }
    }

    private static void testPttControl(){
        PttControl gate=new PttControl();
        PttControl.Source screen=PttControl.Source.SCREEN,nativeKey=PttControl.Source.NATIVE;
        check(!gate.press(nativeKey,false),"native DOWN while offline blocked");
        check(!gate.press(nativeKey,true),"duplicate DOWN cannot arm after channel opens");
        check(!gate.release(nativeKey),"release rejected native press");
        check(gate.press(nativeKey,true),"fresh native DOWN arms");
        check(!gate.press(screen,true),"screen cannot duplicate OEM capture");
        check(!gate.release(screen)&&gate.owner()==nativeKey,"activity pause does not release native PTT");
        gate.cancel();
        check(!gate.press(nativeKey,true),"native timeout requires real UP");
        check(!gate.release(nativeKey),"timeout UP clears latch");
        check(gate.press(screen,true),"ordinary capture available");
        check(!gate.press(nativeKey,true),"native cannot duplicate ordinary capture");
        check(!gate.release(nativeKey)&&gate.owner()==screen,"unowned OEM UP cannot stop screen capture");
        check(gate.release(screen)&&gate.owner()==PttControl.Source.NONE,"ordinary release closes capture");
        check(gate.press(nativeKey,true),"new native capture after release");
        check(gate.release(nativeKey)&&gate.owner()==PttControl.Source.NONE,"native release ends capture");
    }

    private static void testTls() throws Exception {
        try(javax.net.ssl.SSLSocket s=(javax.net.ssl.SSLSocket)BmTls.systemFactory().createSocket()){
            java.util.List<String> protocols=Arrays.asList(s.getEnabledProtocols());
            check(protocols.contains("TLSv1.2"),"API TLS 1.2 enabled");
            check(!protocols.contains("TLSv1")&&!protocols.contains("TLSv1.1")&&!protocols.contains("SSLv3"),"API rejects obsolete protocols");
        }
        javax.net.ssl.SSLHandshakeException handshake=new javax.net.ssl.SSLHandshakeException("test");
        check(BmTls.canRetryWithRoots(handshake,22),"legacy TLS fallback");
        check(!BmTls.canRetryWithRoots(handshake,35),"modern Android no fallback");
        javax.net.ssl.SSLHandshakeException expired=new javax.net.ssl.SSLHandshakeException("test");
        expired.initCause(new java.security.cert.CertificateExpiredException());
        check(!BmTls.canRetryWithRoots(expired,22),"expired certificate no fallback");
        check(BmTls.failure(expired).contains("data"),"certificate date diagnosis");
        check(!BmTls.canRetryWithRoots(new java.net.UnknownHostException(),22),"DNS no TLS fallback");
        check(BmTls.failure(new java.net.UnknownHostException()).contains("DNS"),"DNS diagnosis");
        try{
            BmTls.isrgFactory(new java.io.ByteArrayInputStream(new byte[]{1}),new java.io.ByteArrayInputStream(new byte[]{2}));
            throw new AssertionError("invalid CA accepted");
        }catch(java.security.GeneralSecurityException e){check(true,"invalid CA rejected");}
    }

    private static void testDiscovery(){
        int ip=LanFrame.ipv4("192.168.4.10"),peer=LanFrame.ipv4("192.168.4.11"),other=LanFrame.ipv4("192.168.5.11");
        check(LanDiscoveryFrame.ipString(LanDiscoveryFrame.broadcast(ip,24)).equals("192.168.4.255"),"discovery directed broadcast");
        check(LanDiscoveryFrame.decode(LanDiscoveryFrame.encode(43790),6)==43790,"discovery frame roundtrip");
        rejects(()->LanDiscoveryFrame.encode(43791),"discovery port reserved");
        rejects(()->LanDiscoveryFrame.decode(new byte[6],6),"discovery malformed signature");
        rejects(()->LanDiscoveryFrame.decode(LanDiscoveryFrame.encode(43790),5),"discovery malformed length");
        check(LanDiscoveryFrame.ipString(LanDiscoveryFrame.broadcast(LanFrame.ipv4("8.8.8.8"),24)).equals("8.8.8.255"),"discovery public-address subnet");
        rejects(()->LanDiscoveryFrame.broadcast(LanFrame.ipv4("192.168.4.10"),31),"discovery invalid subnet rejected");
        LanDiscoveryFrame.Directory directory=new LanDiscoveryFrame.Directory(ip,24);
        check(!directory.observe(ip,43790,0),"discovery rejects self");
        check(!directory.observe(other,43790,0),"discovery rejects other subnet");
        check(directory.observe(peer,43790,0),"discovery observes peer");
        check(directory.snapshot(100).get(0).ip.equals("192.168.4.11"),"discovery reports actual source");
        check(!directory.observe(peer,43790,1000),"discovery refresh without duplicate");
        check(directory.observe(peer,43800,1500),"discovery updates port");
        check(directory.snapshot(2000).get(0).port==43800,"discovery updated port");
        check(directory.snapshot(10000).isEmpty(),"discovery expires stale peers");
        for(int j=20;j<50;j++)directory.observe(LanFrame.ipv4("192.168.4."+j),43790,11000);
        check(directory.snapshot(11000).size()==16,"discovery bounded peer list");
    }
    private static java.net.DatagramPacket receive(java.net.DatagramSocket s)throws Exception{java.net.DatagramPacket d=new java.net.DatagramPacket(new byte[1024],1024);s.receive(d);return d;}
    private static byte[] data(java.net.DatagramPacket d){return Arrays.copyOf(d.getData(),d.getLength());}
    private static void answer(java.net.DatagramSocket s,java.net.DatagramPacket d,byte[] bytes)throws Exception{s.send(new java.net.DatagramPacket(bytes,bytes.length,d.getAddress(),d.getPort()));}
    // Independent fixed wire fixture: little endian REWIND01 header + body.
    private static byte[] wire(int type,int seq,byte[] body){
        return ByteBuffer.allocate(18+body.length).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            .put("REWIND01".getBytes(StandardCharsets.US_ASCII)).putShort((short)type).putShort((short)0)
            .putInt(seq).putShort((short)body.length).put(body).array();
    }
    private static int type(java.net.DatagramPacket p){return ByteBuffer.wrap(data(p)).order(java.nio.ByteOrder.LITTLE_ENDIAN).getShort(8)&65535;}
    private static final byte[] CHALLENGE={1,2,3,4};
    private static final byte[] EMPTY=new byte[0];
    private static void testOdtpWire(){
        check(hex(Odtp.encode(Odtp.AUTH,0x01020304,new byte[]{1,2})).equals("524557494e443031030000000403020102000102"),"REWIND independent header vector");
        check(hex(Odtp.proof(CHALLENGE,"test".getBytes(StandardCharsets.UTF_8))).equals("a4eb377e8aa986f2d7967ed3e3e5a89275a6434a7e030070cdcce0f09ad7ee45"),"ODTP digest vector");
        check(hex(Odtp.subscription(724)).equals("07000000d4020000"),"ODTP group subscription vector");
        byte[] callHeader=new byte[32];System.arraycopy("PU8ABC".getBytes(StandardCharsets.US_ASCII),0,callHeader,12,6);
        check(Odtp.sourceCallsign(callHeader).equals("PU8ABC"),"ODTP callsign from super header");
        check(Odtp.sourceCallsign(new byte[12]).isEmpty(),"ODTP short metadata numeric fallback");
        callHeader[12]=(byte)'<';check(Odtp.sourceCallsign(callHeader).isEmpty(),"ODTP malformed callsign rejected");
        byte[] identity=Odtp.identity(0x01020304);
        check(identity[0]==4&&identity[1]==3&&identity[4]==0x21&&identity[identity.length-1]==0,"ODTP terminal service without RF");
        byte[] dat=wire(0x0928,9,new byte[]{1,2,3});Odtp.Packet p=Odtp.decode(dat,dat.length);
        check(p.type==0x0928&&p.seq==9&&Arrays.equals(p.data,new byte[]{1,2,3}),"REWIND decode");
        rejects(()->Odtp.decode(dat,dat.length-1),"REWIND truncation");
        rejects(()->Odtp.decode(new byte[18],18),"REWIND signature");
        rejects(()->Odtp.proof(EMPTY,new byte[]{1}),"ODTP empty challenge");
    }
    private static void testBmFailures() throws Exception {
        for(int scenario=0;scenario<4;scenario++){
            try(java.net.DatagramSocket master=new java.net.DatagramSocket(0,java.net.InetAddress.getLoopbackAddress())){
                master.setSoTimeout(4000);
                Profile p=new Profile("PU0ABC",7241234,"127.0.0.1",master.getLocalPort(),724);
                java.util.concurrent.CountDownLatch done=new java.util.concurrent.CountDownLatch(1);
                java.util.concurrent.atomic.AtomicReference<String> last=new java.util.concurrent.atomic.AtomicReference<>("");
                java.util.concurrent.atomic.AtomicBoolean online=new java.util.concurrent.atomic.AtomicBoolean(false);
                java.util.concurrent.atomic.AtomicBoolean retryable=new java.util.concurrent.atomic.AtomicBoolean(false);
                BmSession session=new BmSession(p,"testpass".getBytes(StandardCharsets.US_ASCII),new BmSession.Events(){
                    public void status(String value){last.set(value);}
                    public void ready(boolean value){if(value)online.set(true);}
                    public void traffic(int a,int b,boolean c){}
                    public void ended(boolean retry){retryable.set(retry);done.countDown();}
                },700,700);
                try{
                    session.start();java.net.DatagramPacket req=receive(master);
                    String expected;
                    if(scenario==0){expected="Sem resposta: desafio";}
                    else if(scenario==1){answer(master,req,wire(0,10,EMPTY));expected="Sem resposta: desafio";} // premature keepalive cannot authenticate
                    else if(scenario==2){answer(master,req,wire(2,10,EMPTY));expected="desafio inválido";}
                    else{
                        answer(master,req,wire(2,10,CHALLENGE));req=receive(master);
                        answer(master,req,wire(0x0100,11,"testpass".getBytes(StandardCharsets.US_ASCII)));expected="ODTP recusado: autenticação";
                    }
                    check(done.await(4,java.util.concurrent.TimeUnit.SECONDS),"ODTP failure ends "+scenario);
                    check(last.get().contains(expected),"ODTP precise diagnosis "+scenario+": "+last.get());
                    check(!online.get(),"ODTP no false ready "+scenario);
                    check(retryable.get()==(scenario<=1),"ODTP retries only transient failure "+scenario);
                    check(!last.get().contains("testpass"),"ODTP trace does not expose secret "+scenario);
                }finally{session.close();}
            }
        }
    }
    private static void testBmSession(boolean reject)throws Exception{
        final int id=7241234;
        final byte[] secret="sample42".getBytes(StandardCharsets.US_ASCII);
        try(java.net.DatagramSocket master=new java.net.DatagramSocket(0,java.net.InetAddress.getLoopbackAddress())){
            master.setSoTimeout(5000);
            Profile p=new Profile("PU0ABC",id,"127.0.0.1",master.getLocalPort(),724);
            final java.util.concurrent.CountDownLatch state=new java.util.concurrent.CountDownLatch(1),rx=new java.util.concurrent.CountDownLatch(1),voiceRx=new java.util.concurrent.CountDownLatch(1),endedRx=new java.util.concurrent.CountDownLatch(1),echoVoice=new java.util.concurrent.CountDownLatch(1),echoRxHeader=new java.util.concurrent.CountDownLatch(1),ignoredSelf=new java.util.concurrent.CountDownLatch(1);
            final java.util.concurrent.atomic.AtomicReference<String> observed=new java.util.concurrent.atomic.AtomicReference<>("");
            final java.util.concurrent.atomic.AtomicBoolean online=new java.util.concurrent.atomic.AtomicBoolean(false);
            final BmSession session=new BmSession(p,secret,new BmSession.Events(){
                public void status(String s){observed.set(s);if(s.contains("conectado")||s.contains("recusado"))state.countDown();}
                public void ready(boolean ready){if(ready)online.set(true);}
                public void traffic(int src,int dst,boolean group){}
                public void voice(byte[] voice){if(voice.length==27&&voice[0]==55)voiceRx.countDown();}
                public void echoVoice(int target){if(target==9990)echoVoice.countDown();}
                public void rejectedHeader(){ignoredSelf.countDown();}
                public void trafficEnded(){if(rx.getCount()==0)endedRx.countDown();}
                public void traffic(int src,int dst,boolean group,String call){if(src==7240001&&dst==724&&group&&"PU8ABC".equals(call))rx.countDown();if(src==id&&dst==id&&!group)echoRxHeader.countDown();}
            });
            try{
                check(!session.beginTx(),"no TX before authentication");
                session.start();java.net.DatagramPacket req=receive(master);
                check(type(req)==0&&Arrays.equals(data(req),wire(0,0,Odtp.identity(id))),"ODTP first terminal keepalive");
                answer(master,req,wire(2,20,CHALLENGE));req=receive(master);
                check(Arrays.equals(data(req),wire(3,1,Odtp.proof(CHALLENGE,secret))),"ODTP authentication");
                if(reject){
                    answer(master,req,wire(0x0929,21,new byte[]{1,0,0,0}));
                    check(state.await(3,java.util.concurrent.TimeUnit.SECONDS)&&observed.get().contains("recusado")&&!online.get(),"ODTP rejects bad credentials");return;
                }
                check(!online.get(),"ODTP no connected status before authenticated keepalive");
                answer(master,req,wire(0,21,EMPTY));req=receive(master);
                check(state.await(3,java.util.concurrent.TimeUnit.SECONDS)&&online.get(),"ODTP authenticated and keepalive confirmed");
                check(Arrays.equals(data(req),wire(0x0900,2,new byte[]{1,0,0,0})),"ODTP config superheaders");
                req=receive(master);
                check(Arrays.equals(data(req),wire(0x0901,3,new byte[]{7,0,0,0,(byte)212,2,0,0})),"ODTP TG subscription");
                answer(master,req,wire(0x0901,22,Odtp.subscription(724)));
                byte[] header=ByteBuffer.allocate(32).order(java.nio.ByteOrder.LITTLE_ENDIAN).putInt(7).putInt(7240001).putInt(724).put("PU8ABC".getBytes(StandardCharsets.US_ASCII)).array();
                answer(master,req,wire(0x0928,23,header));
                check(rx.await(3,java.util.concurrent.TimeUnit.SECONDS),"ODTP RX source and TG metadata");
                byte[] burst=new byte[27];burst[0]=55;
                answer(master,req,wire(0x0920,24,burst));
                check(voiceRx.await(3,java.util.concurrent.TimeUnit.SECONDS),"ODTP audio burst delivered");
                check(!session.beginTx(),"half duplex blocks TX while receiving");
                answer(master,req,wire(0x0912,25,EMPTY));
                check(endedRx.await(3,java.util.concurrent.TimeUnit.SECONDS),"RX terminator releases channel");
                check(session.beginTx(),"TX allowed after authenticated subscription");
                check(session.offerVoice(burst),"accept 27-byte AMBE burst");
                req=receive(master);Odtp.Packet realtime=Odtp.decode(data(req),data(req).length);
                check(realtime.type==0x0928&&realtime.flags==1&&realtime.seq==0&&realtime.data.length==32,"TX realtime superheader");
                req=receive(master);realtime=Odtp.decode(data(req),data(req).length);
                check(realtime.type==0x0911&&realtime.flags==1&&realtime.seq==1&&hex(realtime.data).equals("0000000002d46e7e12f96e43"),"TX voice LC header: "+hex(realtime.data));
                req=receive(master);realtime=Odtp.decode(data(req),data(req).length);
                check(realtime.type==0x0920&&realtime.flags==1&&realtime.seq==2&&Arrays.equals(burst,realtime.data),"TX actual AMBE bytes");
                session.endTx();req=receive(master);check(type(req)==0x0912,"TX releases with terminator");
                check(!session.offerVoice(burst),"no voice after release");
                check(!session.beginTx(1234),"reject arbitrary private destination");
                long echoDeadline=System.nanoTime()+java.util.concurrent.TimeUnit.SECONDS.toNanos(1);
                while(!session.canTx()&&System.nanoTime()<echoDeadline)Thread.sleep(5);
                check(session.beginTx(9990),"explicit private echo allowed");
                check(session.offerVoice(burst),"private echo accepts voice");
                req=receive(master);realtime=Odtp.decode(data(req),data(req).length);
                ByteBuffer privateHeader=ByteBuffer.wrap(realtime.data).order(java.nio.ByteOrder.LITTLE_ENDIAN);
                check(realtime.type==0x0928&&privateHeader.getInt()==5&&privateHeader.getInt()==id&&privateHeader.getInt()==9990,"echo private superheader kind and destination");
                req=receive(master);realtime=Odtp.decode(data(req),data(req).length);
                check(realtime.type==0x0911&&(realtime.data[0]&63)==3&&((realtime.data[3]&255)<<16|(realtime.data[4]&255)<<8|(realtime.data[5]&255))==9990,"echo private LC kind and destination");
                req=receive(master);check(type(req)==0x0920,"echo transmits only explicit voice");
                session.endTx();req=receive(master);check(type(req)==0x0912,"echo releases with terminator");
                // Some echo implementations may return the original source ID. Permit it only
                // for a private reply to this terminal after a real private echo TX.
                byte[] selfHeader=ByteBuffer.allocate(32).order(java.nio.ByteOrder.LITTLE_ENDIAN).putInt(7).putInt(id).putInt(724).array();
                answer(master,req,wire(0x0928,30,selfHeader));
                check(ignoredSelf.await(2,java.util.concurrent.TimeUnit.SECONDS),"normal self group is still filtered");
                byte[] echoHeader=ByteBuffer.allocate(32).order(java.nio.ByteOrder.LITTLE_ENDIAN).putInt(5).putInt(id).putInt(id).array();
                answer(master,req,wire(0x0928,31,echoHeader));
                check(echoRxHeader.await(2,java.util.concurrent.TimeUnit.SECONDS),"addressed private echo with own source in window");
                answer(master,req,wire(0x0920,32,burst));
                check(echoVoice.await(2,java.util.concurrent.TimeUnit.SECONDS),"private echo voice reaches RX callback");
                answer(master,req,wire(0x0912,33,EMPTY));
                session.close();req=receive(master);
                check(type(req)==1&&data(req).length==18,"ODTP graceful close");
            }finally{session.close();}
        }
    }
}
