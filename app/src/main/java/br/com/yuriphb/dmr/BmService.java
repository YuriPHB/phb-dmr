// SPDX-License-Identifier: GPL-3.0-only
package br.com.yuriphb.dmr;

import android.app.*;
import android.content.*;
import android.os.*;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import br.com.yuriphb.dmr.core.PttControl;
import java.util.concurrent.atomic.AtomicInteger;
import br.com.yuriphb.dmr.core.BmSession;
import br.com.yuriphb.dmr.core.Profile;
import java.util.*;

/**
 * Process-local, user-started foreground terminal. Activity is only a view.
 * All state mutations occur on the main looper; UDP is owned by BmSession.
 * Credentials never enter an Intent, notification, log or persistent retry queue.
 */
public final class BmService extends Service {
    private static final String CHANNEL="bm_terminal";
    private static final String STOP="br.com.yuriphb.dmr.STOP_BM";
    private static final int NOTIFICATION=724, MAX_RETRIES=6;
    private static volatile BmService instance;
    private static Profile pendingProfile;
    private static byte[] pendingSecret;
    private static volatile boolean requested,online,subscribed,tx;
    private static volatile long lastVoice;
    private static boolean audioFailed;
    private static String state="",traffic="";
    private static long lastRx;
    private static long notBefore;
    private static int tg,echoTarget,privateTarget;
    private static volatile boolean meterVisible,txLocked;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private Profile profile;
    private byte[] secret;
    private volatile BmSession session;
    private volatile BmAudio audio;
    private PowerManager.WakeLock wake;
    private volatile int generation; private int retries;
    private volatile boolean shuttingDown;
    private RadioIdDirectory directory;
    private ReceiveHistory history;
    private final PttControl ptt=new PttControl();
    private BmMicrophone microphone;
    private volatile int micEpoch;private int foregroundTypes;
    private volatile int micLevel,txDb=-60;
    private int audioRestarts,rxCalls,txCalls;private long connectedAt,txStarted;private String txToken="";
    private final AtomicInteger superHeaders=new AtomicInteger(),lcHeaders=new AtomicInteger(),configAcks=new AtomicInteger(),gaps=new AtomicInteger(),duplicates=new AtomicInteger();
    private boolean nativeRegistered;
    private String txDetail="TX: sem teste",echoDetail="Eco: sem teste";
    private final AtomicInteger txPackets=new AtomicInteger(),rxPackets=new AtomicInteger(),rejectedHeaders=new AtomicInteger();
    private int echoEpoch;
    private final Runnable pttTimeout=()->stopCapture("Limite PTT 60s; solte e pressione novamente");
    private final BroadcastReceiver nativeKeys=new BroadcastReceiver(){
        @Override public void onReceive(Context context,Intent intent){
            String action=intent.getAction();
            if(NativePttProfile.DOWN.equals(action)&&nativeMode()){
                traceVoice("PTT nativo: DOWN");requestCapture(PttControl.Source.NATIVE);
            }else if(NativePttProfile.UP.equals(action)){
                if(nativeMode())traceVoice("PTT nativo: UP");
                releaseCapture(PttControl.Source.NATIVE);
            }
        }
    };
    private Contact contact,lastContact;
    private static final class Contact {
        int source,dest;boolean group;long firstVoice,lastVoiceAt;
        String call,name="",historyToken="";
        Contact(int source,int dest,boolean group,String call){this.source=source;this.dest=dest;this.group=group;this.call=call;}
        String display(){return (call.isEmpty()?(source>0?"ID "+source:"RX…"):call+" • ID "+source)+"\n"+(name.isEmpty()?"":name+" • ")+(group?"TG ":"ID ")+dest;}
    }

    static boolean active(){return requested;}
    static boolean ready(){return online;}
    static boolean voiceAvailable(){return NativeVocoder.AVAILABLE&&!audioFailed;}
    static boolean subscribed(){return subscribed;}
    static boolean receiving(){return online&&lastVoice!=0&&SystemClock.elapsedRealtime()-lastVoice<1200;}
    static boolean transmitting(){return tx;}
    static boolean canTx(){if(txLocked)return false;BmService i=instance;BmSession s=i==null?null:i.session;return online&&subscribed&&!tx&&voiceAvailable()&&s!=null&&s.canTx();}
    static boolean beginTx(){BmService i=instance;return i!=null&&i.requestCapture(PttControl.Source.SCREEN);}
    static void endTx(){BmService i=instance;if(i!=null)i.releaseCapture(PttControl.Source.SCREEN);}
    static boolean nativeMode(){BmService i=instance;return i!=null&&i.nativeRegistered&&i.getSharedPreferences("profile",MODE_PRIVATE).getBoolean(NativePttProfile.PREF,false);}
    static boolean nativeAvailable(){BmService i=instance;return i!=null&&i.nativeRegistered;}
    static void nativeRelease(){BmService i=instance;if(i!=null)i.releaseCapture(PttControl.Source.NATIVE);}
    static boolean captureActive(){BmService i=instance;return i!=null&&i.ptt.owner()!=PttControl.Source.NONE;}
    static boolean locked(){return txLocked;}
    static void lock(boolean value){txLocked=value;BmService i=instance;if(value&&i!=null)i.stopCapture("TX bloqueado");}
    static void meterVisible(boolean value){meterVisible=value;BmService i=instance;if(i!=null&&i.audio!=null)i.audio.meter(value);}
    static int txDb(){BmService i=instance;return i==null||!meterVisible?-60:i.txDb;}
    static int rxDb(){BmService i=instance;return i==null||i.audio==null||!meterVisible?-60:i.audio.level();}
    static int rxPercent(){BmService i=instance;return i==null||i.audio==null||!meterVisible?0:i.audio.percent();}
    static int txPercent(){BmService i=instance;return i==null||!meterVisible?0:i.micLevel;}
    static int rxSource(){BmService i=instance;Contact c=i==null?null:(i.contact!=null?i.contact:i.lastContact);return c==null?0:c.source;}
    static String rxCall(){BmService i=instance;Contact c=i==null?null:(i.contact!=null?i.contact:i.lastContact);return c==null?"":c.call;}
    static String rxName(){BmService i=instance;Contact c=i==null?null:(i.contact!=null?i.contact:i.lastContact);return c==null?"":c.name;}
    static int rxDest(){BmService i=instance;Contact c=i==null?null:(i.contact!=null?i.contact:i.lastContact);return c==null?0:c.dest;}
    static boolean rxGroup(){BmService i=instance;Contact c=i==null?null:(i.contact!=null?i.contact:i.lastContact);return c==null||c.group;}
    static boolean hasContact(){BmService i=instance;return i!=null&&(i.contact!=null||i.lastContact!=null);}
    static boolean contactIsLast(){BmService i=instance;return i!=null&&i.contact==null&&i.lastContact!=null;}
    static String lastContact(){BmService i=instance;Contact c=i==null?null:i.lastContact;return c==null?"":"Último: "+c.display();}
    static String stationStats(){BmService i=instance;return i==null||!online?"Sessão inativa":"Sessão "+Math.max(0,(SystemClock.elapsedRealtime()-i.connectedAt)/1000)+"s • RX "+i.rxCalls+" / TX "+i.txCalls;}
    static long callSeconds(){BmService i=instance;if(i==null)return 0;long start=tx?i.txStarted:i.contact==null?0:i.contact.firstVoice;return start<=0?0:Math.max(0,(SystemClock.elapsedRealtime()-start)/1000);}
    static int microphoneLevel(){BmService i=instance;return i==null?0:i.micLevel;}
    static String echoSummary(){BmService i=instance;return i==null?"Eco: offline":i.echoDetail;}
    static String voiceReport(){
        BmService i=instance;if(i==null)return "Voz: sessão BM inativa";
        return i.txDetail+"\n"+i.echoDetail+"\nTX pacotes: "+i.txPackets.get()+" | RX: "+i.rxPackets.get()+" | cabeçalhos descartados: "+i.rejectedHeaders.get()+"\nSuper: "+i.superHeaders.get()+" • LC: "+i.lcHeaders.get()+" • CONFIG ACK: "+i.configAcks.get()+"\nLacunas seq: "+i.gaps.get()+" • duplicados: "+i.duplicates.get();
    }
    private void localBeep(){if(tx||receiving()||captureActive())return;try{
        android.media.ToneGenerator tone=new android.media.ToneGenerator(android.media.AudioManager.STREAM_MUSIC,35);
        tone.startTone(android.media.ToneGenerator.TONE_PROP_BEEP,70);handler.postDelayed(tone::release,250);
    }catch(RuntimeException ignored){}}
    private void traceVoice(String line){android.util.Log.i("YuriPHB-DMR",line);}
    private boolean enableMicForeground(){
        if(Build.VERSION.SDK_INT<30)return true;
        try{
            int types=foregroundTypes|ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE;
            if(types!=foregroundTypes){startForeground(NOTIFICATION,notification(),types);foregroundTypes=types;}
            return true;
        }catch(RuntimeException e){txDetail="TX: microfone não autorizado pelo Android";traceVoice(txDetail);return false;}
    }
    private boolean requestCapture(PttControl.Source source){
        BmSession active=session;
        boolean permission=checkCallingOrSelfPermission(android.Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED;
        boolean ready=!txLocked&&online&&subscribed&&!tx&&voiceAvailable()&&permission&&active!=null&&active.canTx()&&(microphone==null||!microphone.busy());
        if(!ptt.press(source,ready)){
            if(!ready&&!captureActive()){txDetail=permission?"TX: canal/codec/mic não pronto":"TX: autorize microfone";traceVoice(txDetail);}
            return false;
        }
        if(!enableMicForeground()||!(privateTarget!=0?active.beginPrivate(privateTarget):active.beginTx(echoTarget))){ptt.cancel();return false;}
        final int epoch=++micEpoch;micLevel=0;
        txDetail="TX: preparando ( "+(source==PttControl.Source.NATIVE?"nativo":"tela")+" )";
        traceVoice(txDetail);
        if(echoTarget!=0){echoEpoch++;echoDetail="Eco "+echoTarget+": preparando TX";}
        microphone=new BmMicrophone(new BmMicrophone.Sink(){
            public boolean burst(byte[] ambe){return active.offerVoice(ambe);}
            public boolean meterEnabled(){return meterVisible;}
            public void meter(int percent){if(epoch==micEpoch)micLevel=percent;}
            public void dbfs(int value){if(epoch==micEpoch)txDb=value;}
            public void ended(String result){handler.post(()->{if(epoch==micEpoch&&captureActive())stopCapture(result);});}
        });
        try{microphone.start();handler.postDelayed(pttTimeout,60000L);return true;}
        catch(RuntimeException e){stopCapture("falha ao iniciar microfone");return false;}
    }
    private void releaseCapture(PttControl.Source source){
        if(ptt.release(source))finishCapture("PTT solto");
    }
    private void stopCapture(String reason){
        if(ptt.owner()==PttControl.Source.NONE)return;
        ptt.cancel();finishCapture(reason);
    }
    private void finishCapture(String reason){
        handler.removeCallbacks(pttTimeout);micEpoch++;micLevel=0;txDb=-60;
        if(microphone!=null)microphone.close();
        BmSession active=session;if(active!=null)active.endTx();
        traceVoice("PTT: "+reason);
        if(!tx){
            txDetail="TX: "+reason;
            if(echoTarget!=0&&echoDetail.contains("preparando TX"))echoDetail="Eco: nenhum pacote confirmado";
        }
    }

    static int echoTarget(){return requested?echoTarget:0;}
    static boolean setEchoTarget(int target){
        if(target!=0&&target!=9990&&target!=724997)return false;
        if(!online||!subscribed||tx||captureActive()||!canTx())return false;
        privateTarget=0;echoTarget=target;instance.echoEpoch++;instance.echoDetail=target==0?"Eco: desligado":"Eco "+target+": aguarde PTT";return true;
    }
    static int privateTarget(){return requested?privateTarget:0;}
    static boolean setPrivateTarget(int id){
        BmService i=instance;
        if(i==null||!canTx()||captureActive()||(id!=0&&(id<1000000||id>9999999||i.profile.id==id)))return false;
        echoTarget=0;privateTarget=id;i.echoEpoch++;return true;
    }
    // Controlled session replacement, not a speculative subscribe/unsubscribe on a live stream.
    static boolean changeTg(int target){
        BmService i=instance;if(i==null||target<1||target>16777215||target==9990||target==724997||!canTx()||captureActive())return false;
        if(target==tg)return true;
        BmSession old=i.session;
        i.stopCapture("troca TG");i.finishRx();i.finishTx();i.generation++;i.online=false;i.subscribed=false;i.tx=false;lastVoice=0;traffic="";echoTarget=0;privateTarget=0;
        i.session=null;if(old!=null)old.close();if(i.audio!=null)i.audio.reset();
        i.profile=new Profile(i.profile.callsign,i.profile.id,i.profile.host,i.profile.port,target);tg=target;
        i.getSharedPreferences("profile",MODE_PRIVATE).edit().putInt("tg",target).apply();
        i.retries=0;i.status("Trocando TG; aguardando nova inscrição");
        int token=i.generation;i.handler.postDelayed(()->{if(i.valid(token))i.connect();},1500);return true;
    }
    private void finishRx(){
        Contact c=contact;if(c!=null&&c.firstVoice>0){history.finish(c.historyToken,Math.max(0,c.lastVoiceAt-c.firstVoice+60));lastContact=c;}
        contact=null;traffic="";
    }
    private void finishTx(){if(!txToken.isEmpty()&&history!=null){history.finish(txToken,SystemClock.elapsedRealtime()-txStarted);txToken="";}txStarted=0;}
    private void lookup(Contact received,int current){
        int source=received.source;
        if(source>0&&directory!=null)directory.resolve(source,identity->handler.post(()->{
            if(!valid(current)||received.source!=source)return;
            if(!identity.call.isEmpty()&&received.call.isEmpty())received.call=identity.call;
            received.name=identity.name;
            if(contact==received)traffic=received.display();
            if(!received.historyToken.isEmpty())history.enrich(received.historyToken,received.call,received.name);
        }));
    }
    private void createAudio(){
        if(!NativeVocoder.AVAILABLE)return;
        audio=new BmAudio(message->handler.post(()->{
            if(shuttingDown)return;audioFailed=true;stopCapture("falha de reprodução");status(message);
            if(audioRestarts++<1){BmAudio prev=audio;audio=null;if(prev!=null)prev.close();
                handler.postDelayed(()->{if(requested&&!shuttingDown&&audio==null){audioFailed=false;createAudio();}},2000);}
        }));
        audio.meter(meterVisible);
    }
    static String state(){return state;}
    static String trafficDestination(){
        BmService i=instance;Contact c=i==null?null:i.contact;
        return c==null?"":(c.group?"TG ":"ID ")+c.dest;
    }
    static int activeTg(){return requested?tg:0;}
    static String traffic(){
        return online&&(receiving()||SystemClock.elapsedRealtime()-lastRx<6000)?traffic:"";
    }
    static boolean canStart(){return !requested&&instance==null&&SystemClock.elapsedRealtime()>=notBefore;}
    static void record(Context c,String value){
        state=value;
        SharedPreferences prefs=c.getSharedPreferences("profile",MODE_PRIVATE);
        ArrayDeque<String> lines=new ArrayDeque<>();
        for(String line:prefs.getString("bmTrace","").split("\\n"))if(!line.isEmpty())lines.add(line);
        while(lines.size()>=16)lines.removeFirst();
        lines.add(new java.text.SimpleDateFormat("HH:mm:ss",Locale.ROOT).format(new Date())+"  "+value);
        StringBuilder out=new StringBuilder();
        for(String line:lines){if(out.length()>0)out.append('\n');out.append(line);}
        prefs.edit().putString("bmTrace",out.toString()).putString("bmLastState",value).apply();
        android.util.Log.i("YuriPHB-DMR",value);
    }
    static void start(Context c,Profile p,byte[] password){
        if(!canStart())throw new IllegalStateException("BM busy");
        pendingProfile=p;pendingSecret=password.clone();
        requested=true;online=false;subscribed=false;tx=false;lastVoice=0;audioFailed=false;traffic="";echoTarget=0;privateTarget=0;tg=p.talkgroup;txLocked=c.getSharedPreferences("profile",MODE_PRIVATE).getBoolean("txLocked",false);
        record(c,"Preparando serviço BM");
        try{
            Intent intent=new Intent(c,BmService.class);
            if(Build.VERSION.SDK_INT>=26)c.startForegroundService(intent);else c.startService(intent);
        }catch(RuntimeException e){
            clearPending();requested=false;record(c,"Serviço BM não iniciado: "+e.getClass().getSimpleName());throw e;
        }
    }
    private static void clearPending(){
        if(pendingSecret!=null)Arrays.fill(pendingSecret,(byte)0);
        pendingSecret=null;pendingProfile=null;
    }
    static void stop(Context c,String reason){
        boolean hadSession=requested;
        clearPending();requested=false;online=false;subscribed=false;tx=false;lastVoice=0;traffic="";echoTarget=0;privateTarget=0;
        if(hadSession)notBefore=SystemClock.elapsedRealtime()+1500;
        if(instance!=null)instance.shutdown();
        if(hadSession||!"BM offline".equals(reason))record(c,reason);
    }
    @Override public void onCreate(){
        super.onCreate();instance=this;
        if(Build.VERSION.SDK_INT>=26){
            NotificationChannel channel=new NotificationChannel(CHANNEL,"Terminal BrandMeister",NotificationManager.IMPORTANCE_LOW);
            getSystemService(NotificationManager.class).createNotificationChannel(channel);
        }
        if(Build.VERSION.SDK_INT>=29){
            foregroundTypes=Build.VERSION.SDK_INT>=34?ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE:0;
            startForeground(NOTIFICATION,notification(),foregroundTypes);
        }else startForeground(NOTIFICATION,notification());
    }
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        if(intent!=null&&STOP.equals(intent.getAction())){
            stop(this,"BM offline: desconectado pelo usuário");return START_NOT_STICKY;
        }
        if(shuttingDown)return START_NOT_STICKY;
        if(profile!=null)return START_NOT_STICKY; // duplicate start cannot create another socket
        if(!requested||pendingProfile==null||pendingSecret==null){shutdown();return START_NOT_STICKY;}
        profile=pendingProfile;secret=pendingSecret;pendingProfile=null;pendingSecret=null;
        try{
            PowerManager pm=(PowerManager)getSystemService(POWER_SERVICE);
            wake=pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"YuriPHB:BM-terminal");
            wake.setReferenceCounted(false);wake.acquire();
            directory=new RadioIdDirectory(this);history=new ReceiveHistory(this);
            nativeRegistered=NativePttProfile.register(this,nativeKeys,handler);
            traceVoice(nativeRegistered?"PTT nativo: receptor protegido disponível":"PTT nativo: perfil não disponível; tecla convencional");
            createAudio();

            connect();
        }catch(RuntimeException e){
            status("Serviço BM: "+e.getClass().getSimpleName());shutdown();
        }
        return START_NOT_STICKY; // never restart a credential-bearing session after process death
    }
    private void connect(){
        if(!requested||shuttingDown||secret==null)return;
        final int current=++generation;
        online=false;subscribed=false;tx=false;lastVoice=0;traffic="";contact=null;
        status(retries==0?"Conectando ODTP/UDP":"Reconectando ODTP/UDP ("+retries+"/"+MAX_RETRIES+")");
        try{
            session=new BmSession(profile,secret,new BmSession.Events(){
                private boolean voiceReported,sentVoice;
                public void status(String value){handler.post(()->{if(valid(current))BmService.this.status(value);});}
                public void ready(boolean value){handler.post(()->{
                    if(!valid(current))return;
                    online=value;if(value){connectedAt=SystemClock.elapsedRealtime();handler.postDelayed(()->{if(valid(current)&&online&&subscribed)retries=0;},30000);}else {stopCapture("sessão perdida");echoEpoch++;if(echoTarget>0)echoDetail="Eco: sessão perdida";if(audio!=null)audio.reset();finishRx();finishTx();subscribed=false;tx=false;lastVoice=0;}
                    updateNotification();
                });}
                public void traffic(int source,int dest,boolean group){}
                public void subscription(boolean confirmed){handler.post(()->{if(valid(current)){subscribed=confirmed;if(!confirmed)stopCapture("TG não confirmado");}});}
                public void txState(boolean sending){if(sending)sentVoice=false;handler.post(()->{
                    if(!valid(current))return;
                    tx=sending;
                    if(sending){txStarted=SystemClock.elapsedRealtime();txDetail="TX: enviando pacotes ODTP";traceVoice(txDetail);}
                    else {boolean hadTx=!txToken.isEmpty();finishTx();if(captureActive())stopCapture("TX terminado pelo motor");if(hadTx&&getSharedPreferences("profile",MODE_PRIVATE).getBoolean("radioBips",false))localBeep();}

                    updateNotification();
                });}
                public void txPacket(){
                    txPackets.incrementAndGet();if(sentVoice)return;sentVoice=true;
                    handler.post(()->{if(valid(current)&&txToken.isEmpty()){
                        int dest=privateTarget!=0?privateTarget:echoTarget!=0?echoTarget:tg;
                        txToken=history.add(System.currentTimeMillis(),profile.id,dest,privateTarget==0&&echoTarget==0,profile.callsign,"",true);txCalls++;
                    }});
                }
                public void rejectedHeader(){rejectedHeaders.incrementAndGet();}
                public void headerSeen(int type,boolean ok){if(!ok)return;if(type==0x0928)superHeaders.incrementAndGet();else if(type==0x0911)lcHeaders.incrementAndGet();else if(type==0x0900)configAcks.incrementAndGet();}
                public void sequenceGap(int missing){gaps.addAndGet(missing);}
                public void duplicateVoice(){duplicates.incrementAndGet();}
                public void txFinished(int privateId,int packets){handler.post(()->{
                    if(!valid(current))return;
                    txDetail="TX: "+packets+" pacotes enviados; terminador";traceVoice(txDetail);
                    if(privateId!=0){
                        final int token=++echoEpoch;
                        echoDetail="Eco "+privateId+": aguardando retorno";traceVoice(echoDetail);
                        handler.postDelayed(()->{if(valid(current)&&token==echoEpoch){
                            echoDetail="Eco "+privateId+": sem retorno compatível em 15s";traceVoice(echoDetail);
                        }},15000L);
                    }
                });}
                public void echoVoice(int privateId){handler.post(()->{
                    if(valid(current)){echoEpoch++;echoDetail="Eco "+privateId+": voz recebida (confira alto-falante)";traceVoice(echoDetail);}
                });}
                public void voice(byte[] payload){
                    if(!valid(current))return;
                    rxPackets.incrementAndGet();
                    BmAudio player=audio;if(player!=null)player.offer(payload);lastVoice=SystemClock.elapsedRealtime();
                    long at=SystemClock.elapsedRealtime();
                    if(!voiceReported){voiceReported=true;handler.post(()->{
                        if(valid(current)&&online&&contact!=null&&contact.historyToken.isEmpty()){
                            contact.firstVoice=at;contact.lastVoiceAt=at;
                            contact.historyToken=history.add(System.currentTimeMillis(),contact.source,contact.dest,contact.group,contact.call,contact.name);rxCalls++;lastContact=contact;
                        }
                    });}
                }
                public void trafficEnded(){voiceReported=false;final long at=lastVoice;lastVoice=0;handler.post(()->{if(valid(current)){if(contact!=null)contact.lastVoiceAt=Math.max(contact.lastVoiceAt,at);finishRx();}});}
                public void traffic(int source,int dest,boolean group,String callsign){
                    voiceReported=false;BmAudio player=audio;if(player!=null)player.reset();handler.post(()->{
                        if(!valid(current)||!online)return;
                        finishRx();Contact received=new Contact(source,dest,group,callsign);contact=received;lastRx=SystemClock.elapsedRealtime();traffic=received.display();lookup(received,current);
                    });
                }
                public void trafficUpdated(int source,int dest,boolean group,String callsign){handler.post(()->{
                    if(!valid(current)||contact==null)return;
                    Contact c=contact;if(c.source!=0&&c.source!=source)return;
                    c.source=source;c.dest=dest;c.group=group;if(!callsign.isEmpty())c.call=callsign;
                    traffic=c.display();history.identify(c.historyToken,source,dest,group,c.call);lookup(c,current);
                });}
                public void ended(boolean retryable){handler.post(()->{
                    if(!valid(current))return;
                    stopCapture("sessão encerrada");session=null;online=false;subscribed=false;tx=false;lastVoice=0;traffic="";
                    if(retryable&&retries<MAX_RETRIES){
                        if(getSharedPreferences("profile",MODE_PRIVATE).getBoolean("lossBip",false))localBeep();
                        long delay=retryDelay(++retries);
                        status(state+"; nova tentativa em "+(delay/1000)+"s ("+retries+"/"+MAX_RETRIES+")");
                        handler.postDelayed(()->{if(valid(current))connect();},delay);
                    }else{
                        if(retryable)status(state+"; reconexões esgotadas");
                        shutdown();
                    }
                });}
            });
            session.start();
        }catch(RuntimeException e){
            status("BM: não iniciou sessão ("+e.getClass().getSimpleName()+")");shutdown();
        }
    }
    static long retryDelay(int n){return Math.min(120000L,10000L<<(Math.max(1,Math.min(n,6))-1));}
    private boolean valid(int n){return instance==this&&requested&&!shuttingDown&&n==generation;}
    private void status(String value){record(this,value);updateNotification();}
    private Notification notification(){
        int flags=PendingIntent.FLAG_UPDATE_CURRENT|(Build.VERSION.SDK_INT>=23?PendingIntent.FLAG_IMMUTABLE:0);
        Intent open=new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent ui=PendingIntent.getActivity(this,0,open,flags);
        PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,BmService.class).setAction(STOP),flags);
        Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,CHANNEL):new Notification.Builder(this);
        return b.setSmallIcon(android.R.drawable.stat_notify_sync).setContentTitle("PHB DMR • "+(echoTarget>0?"ECO "+echoTarget:"TG "+tg))
            .setContentText(tx?"Transmitindo (PTT)":state.isEmpty()?"Terminal BM":state).setContentIntent(ui).setOngoing(true)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel,"Desconectar",stop).build();
    }
    private void updateNotification(){
        if(!shuttingDown){NotificationManager nm=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);if(nm!=null)nm.notify(NOTIFICATION,notification());}
    }
    private void shutdown(){
        if(shuttingDown)return;
        shuttingDown=true;stopCapture("serviço encerrado");if(contact!=null)contact.lastVoiceAt=Math.max(contact.lastVoiceAt,lastVoice);finishRx();finishTx();generation++;handler.removeCallbacksAndMessages(null);
        if(nativeRegistered){try{unregisterReceiver(nativeKeys);}catch(RuntimeException ignored){}nativeRegistered=false;}
        if(instance==this){clearPending();requested=false;online=false;subscribed=false;tx=false;lastVoice=0;traffic="";echoTarget=0;privateTarget=0;notBefore=SystemClock.elapsedRealtime()+1500;}
        if(session!=null){session.close();session=null;}
        if(audio!=null){audio.close();audio=null;}
        if(directory!=null){directory.close();directory=null;}
        if(secret!=null){Arrays.fill(secret,(byte)0);secret=null;}
        if(wake!=null){if(wake.isHeld())wake.release();wake=null;}
        stopForeground(true);stopSelf();
    }
    @Override public void onDestroy(){
        boolean interrupted=!shuttingDown&&requested;
        shutdown();
        if(instance==this){instance=null;if(interrupted)record(this,"BM offline: serviço interrompido pelo sistema");}
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent){return null;}
}
