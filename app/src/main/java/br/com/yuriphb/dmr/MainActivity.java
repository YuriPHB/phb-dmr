// SPDX-License-Identifier: GPL-3.0-only
package br.com.yuriphb.dmr;

import android.app.Activity;
import android.app.AlertDialog;
import android.util.TypedValue;
import android.net.Uri;
import java.nio.charset.StandardCharsets;
import java.io.*;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.media.*;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.provider.Settings;
import android.text.InputType;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.view.inputmethod.EditorInfo;
import android.os.BatteryManager;
import android.text.InputFilter;
import android.text.method.PasswordTransformationMethod;
import android.widget.*;
import br.com.yuriphb.dmr.core.Profile;
import br.com.yuriphb.dmr.core.Odtp;
import br.com.yuriphb.dmr.core.BmTls;
import br.com.yuriphb.dmr.core.LanFrame;
import br.com.yuriphb.dmr.core.LanDiscoveryFrame;
import java.net.*;
import java.util.*;

/** UI for separate local microphone/LAN modes and the foreground DMR service. */
public final class MainActivity extends Activity {
    private static final String VERSION="1.0";
    private static final int BG=Color.rgb(12,18,24), PANEL=Color.rgb(27,42,49), INK=Color.rgb(244,248,250),
        ACCENT=Color.rgb(97,225,199), MUTED=Color.rgb(183,197,203), RED=Color.rgb(176,40,52), AMBER=Color.rgb(255,207,92),
        RX_GREEN=Color.rgb(74,222,128), RX_PANEL=Color.rgb(10,54,32), READY_PANEL=Color.rgb(13,71,66), NAV_PANEL=Color.rgb(10,20,28), TX_RED=Color.rgb(248,113,113), TX_PANEL=Color.rgb(74,16,22), IDLE_BORDER=Color.rgb(38,92,104);
    private static final int SCAN_PTT=216, SCAN_SOS=138, TOT_MS=60000;
    static final int PTT=NavigationRoutes.PTT,RADIO=NavigationRoutes.RADIO,APPS=NavigationRoutes.APPS,AJUST=NavigationRoutes.AJUST,DIAG=NavigationRoutes.DIAG,DMR=NavigationRoutes.DMR,LAN=NavigationRoutes.LAN,TG=NavigationRoutes.TG,IMPORT=NavigationRoutes.IMPORT,DISCOVER=NavigationRoutes.DISCOVER;
    private final NavigationRoutes routes=new NavigationRoutes();
    private int consumedLearningKey=-1,okPttKey=-1;
    static final String IMPORT_ACTION="br.com.yuriphb.dmr.IMPORT_PROFILE";
    private Profile pendingImport;
    private LinearLayout root,content;
    private ScrollView scroll;
    private TextView status,event,meter,lanStatus,bmStatus,top,telemetry,credentialStatus,rxCallView,rxDetailView,appLabel; private View lastControl;
    private int shownPercent; private long lanRxStart;
    CredentialVault vault;
    private EditText nativeEditing;
    private boolean credentialBusy,foreground;
    private int credentialOperation;
    private final Runnable bmTick=new Runnable(){public void run(){if(foreground){syncBm();boolean live=BmService.receiving()||BmService.transmitting()||BmService.captureActive()||(lan!=null&&lan.receiving());handler.postDelayed(this,prefs.getBoolean("ecoUi",false)?700:(live?120:350));}}};
    private final Runnable telemetryTick=new Runnable(){public void run(){if(foreground){refreshTelemetry();handler.postDelayed(this,5000);}}};
    private String bmState="BM offline",bmTraffic="";
    private boolean bmReady,bmPending;
    private TextView bmBadge;
    private final TreeMap<Integer,String> groups=new TreeMap<>();
    private String tgFilter="724";
    private int tgOffset=0;
    private boolean tgLoading=false;
    private String tgState="Lista local";
    private String apiState="Não consultada";
    private Button pttBtn;
    private String lastPttVisual="";
    private final Button[] navButtons=new Button[4];
    private int navSelection=-1;
    private View controlSelection;
    private boolean movingFocus;
    private String heading;
    private final String[] navLabels={"PTT","Rádio","Apps","Ajust"};
    private SharedPreferences prefs;
    private int page=PTT;
    private boolean registered,learning,timedOut,physicalHeld,broadcastHeld;
    private volatile boolean pttHeld,txRequested;
    private final Handler handler=new Handler();
    private volatile LanLink lan;
    private LanDiscovery discovery;
    private WifiManager.MulticastLock multicastLock;
    private boolean lanRequested;
    private String requestedPeer="";
    private int requestedPort=LanLink.DEFAULT_PORT,lanGeneration;
    private long nextLanRetry;
    private int discoveryGeneration;
    private List<LanDiscoveryFrame.Peer> discovered=Collections.emptyList();
    private String discoveryState="Busca desligada";
    private Thread micThread;
    private volatile AudioRecord activeRecord;
    private volatile int micGeneration=0;
    private String linkState="LAN desligada";
    private final Runnable tot=()->{if(pttHeld){timedOut=true;stopPtt("Limite 60s: solte PTT");}};
    private final BroadcastReceiver radioKeys=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent i){
            if(NativePttProfile.DOWN.equals(i.getAction())){
                if(lanRequested&&!BmService.active()&&prefs.getBoolean("firmwarePtt",false)&&!broadcastHeld&&!physicalHeld&&foreground&&page==PTT){
                    broadcastHeld=true;pressPtt("PTT lateral",true);
                }
            }else if(NativePttProfile.UP.equals(i.getAction())&&broadcastHeld){
                broadcastHeld=false;timedOut=false;stopPtt("PTT solto");
            }
        }
    };
    @Override public void onCreate(Bundle s){
        super.onCreate(s);
        prefs=getSharedPreferences("profile",MODE_PRIVATE);vault=new CredentialVault(this);BmService.lock(prefs.getBoolean("txLocked",false));
        int oldPort=prefs.getInt("port",Odtp.PORT);
        if(oldPort==62031||oldPort==62030){
            prefs.edit().putInt("port",Odtp.PORT).remove("bmLastState").apply();
        }
        String last=prefs.getString("bmLastState","");
        if(!last.isEmpty()&&!last.startsWith("BM conectado"))bmState="Último: "+last;
        if(BmService.active()){bmReady=BmService.ready();bmState=BmService.state();bmTraffic=BmService.traffic();}
        if(s!=null){int restored=s.getInt("page",PTT);if(restored>=PTT&&restored<=TG)page=restored;routes.restore(s.getInt("diagOrigin",AJUST),s.getInt("tgOrigin",RADIO));}
        configureScreen();render();handleImport(getIntent());
    }
    @Override protected void onNewIntent(Intent intent){
        super.onNewIntent(intent);setIntent(intent);handleImport(intent);
    }
    private void handleImport(Intent intent){
        if(intent==null||!IMPORT_ACTION.equals(intent.getAction()))return;
        // Never accept credentials or auto-connect from an exported activity's intent.
        // The incoming profile is only a proposal until the user explicitly confirms it.
        setIntent(new Intent(Intent.ACTION_MAIN));
        try{
            if(intent.hasExtra("password")||intent.hasExtra("senha"))throw new IllegalArgumentException();
            Profile p=new Profile(intent.getStringExtra("callsign"),intent.getIntExtra("id",0),
                intent.getStringExtra("host"),terminalPort(intent.getIntExtra("port",0)),intent.getIntExtra("tg",0));
            if(p.id<1000000||p.id>9999999||!officialHost(p.host))throw new IllegalArgumentException();
            pendingImport=p;stopPtt(null);page=IMPORT;render();focusContent();
        }catch(Exception e){toast("Perfil ADB inválido. Confira os dados; não envie senha.");}
    }
    static int terminalPort(int port){return port==62031||port==62030?Odtp.PORT:port;}
    private static boolean officialHost(String host){
        return host.toLowerCase(Locale.ROOT).endsWith(".brandmeister.network")&&
            host.matches("[A-Za-z0-9]+(?:[.-][A-Za-z0-9]+)*");
    }
    private void importPage(){
        final Profile proposed=pendingImport;
        if(proposed==null){addButton("Voltar","import-cancel",()->go(RADIO));return;}
        TextView info=text(proposed.callsign+" | "+proposed.id+"\n"+proposed.host+":"+proposed.port+"\nTG "+proposed.talkgroup,13,INK,true);
        info.setTag("import-preview");info.setFocusable(true);info.setFocusableInTouchMode(true);info.setBackground(focusBg(PANEL));info.setPadding(unit(2),unit(2),unit(2),unit(2));content.addView(info);
        addButton("Confirmar perfil","import-confirm",()->{
            if(credentialBusy){toast("Aguarde a tarefa de senha.");return;}closeBm();closeDiscovery();closeLan();save(proposed);vault.clearIfMismatched(proposed);pendingImport=null;go(DMR);
            View password=root.findViewWithTag("bm-password");
            if(password instanceof EditText){if(vault.hasFor(proposed))selectControl(root.findViewWithTag("bm-connect"));else nativeEditor((EditText)password);}
        });
        addButton("Cancelar","import-cancel",()->{pendingImport=null;go(RADIO);});
        content.addView(text("Desça até Confirmar perfil e use OK. Senha não vem no comando; use o teclado Android após confirmar.",13,MUTED,false));
    }
    @Override public void onWindowFocusChanged(boolean hasFocus){super.onWindowFocusChanged(hasFocus);if(hasFocus){configureScreen();if(nativeEditing!=null)requestIme(nativeEditing);}}
    private void configureScreen(){
        if(small()&&nativeEditing==null){
            getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,WindowManager.LayoutParams.FLAG_FULLSCREEN);
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        }
    }
    @Override protected void onSaveInstanceState(Bundle s){s.putInt("page",page);s.putInt("diagOrigin",routes.diagOrigin());s.putInt("tgOrigin",routes.tgOrigin());super.onSaveInstanceState(s);}
    @Override protected void onStart(){
        super.onStart();
        registered=NativePttProfile.register(this,radioKeys,handler); // LAN only; BM owns its receiver
    }
    @Override protected void onPause(){foreground=false;BmService.meterVisible(false);if(lan!=null)lan.meter(false);handler.removeCallbacks(telemetryTick);handler.removeCallbacks(bmTick);finishNativeEdit(false);physicalHeld=false;broadcastHeld=false;timedOut=false;stopPtt(null);if(root!=null){View v=root.findViewWithTag("bm-password");if(v instanceof EditText){setPasswordVisible((EditText)v,false);((EditText)v).getText().clear();}}super.onPause();}
    @Override protected void onStop(){
        if(registered){try{unregisterReceiver(radioKeys);}catch(Exception ignored){}registered=false;}
        credentialOperation++;bmPending=false;closeDiscovery();stopLanSocket();
        if(credentialBusy&&!BmService.active())reportBm("Preparação interrompida: app em segundo plano");
        super.onStop();
    }
    @Override protected void onResume(){super.onResume();foreground=true;nextLanRetry=0;if(page==DISCOVER&&discovery==null){render();focusContent();}handler.removeCallbacks(telemetryTick);telemetryTick.run();handler.removeCallbacks(bmTick);bmTick.run();refreshStatus();}
    @Override protected void onDestroy(){closeDiscovery();closeLan();stopPtt(null);handler.removeCallbacksAndMessages(null);super.onDestroy();}
    private boolean small(){return getResources().getDisplayMetrics().widthPixels<=240;}
    private int dp(float n){return Math.max(1,(int)(n*getResources().getDisplayMetrics().density+0.5f));}
    private int compactHeight(int fraction,int maximumDp){return small()?Math.max(24,Math.min(36,getResources().getDisplayMetrics().heightPixels/fraction)):dp(maximumDp);}
    private void font(TextView t,int pixels,int normalSp){if(small())t.setTextSize(TypedValue.COMPLEX_UNIT_PX,pixels);else t.setTextSize(normalSp);}
    private int unit(int n){return small()?n:dp(n);}
    private GradientDrawable bg(int c,int border){GradientDrawable d=new GradientDrawable();d.setColor(c);d.setCornerRadius(dp(3));if(border!=0)d.setStroke(dp(1),border);return d;}
    private GradientDrawable panelBg(int fill,int border){GradientDrawable d=new GradientDrawable();d.setColor(fill);d.setCornerRadius(dp(3));d.setStroke(Math.max(1,dp(1)),border);return d;}
    private StateListDrawable focusBg(int normal){
        StateListDrawable d=new StateListDrawable();
        d.addState(new int[]{android.R.attr.state_pressed},bg(READY_PANEL,ACCENT));
        d.addState(new int[]{android.R.attr.state_activated},bg(normal,AMBER));
        d.addState(new int[]{android.R.attr.state_focused},bg(normal,AMBER));
        d.addState(new int[]{},bg(normal,0));return d;
    }
    private TextView text(String s,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(s);font(t,Math.max(11,size),size);t.setTextColor(color);t.setIncludeFontPadding(false);
        if(bold)t.setTypeface(null,Typeface.BOLD);return t;
    }
    private Button button(String s,Runnable a){
        Button b=new Button(this);b.setText(s);b.setTextColor(INK);b.setAllCaps(false);font(b,14,16);
        b.setMinWidth(0);b.setMinimumWidth(0);b.setMinHeight(0);b.setMinimumHeight(0);
        b.setPadding(unit(2),unit(1),unit(2),unit(1));b.setGravity(Gravity.CENTER);
        b.setBackground(focusBg(PANEL));b.setFocusable(true);b.setId(View.generateViewId());
        if(a!=null)b.setOnClickListener(v->a.run());
        return b;
    }
    private Button addButton(String s,String tag,Runnable a){
        Button b=button(s,a);b.setTag(tag);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,compactHeight(5,42));lp.topMargin=unit(2);if(small()&&s.length()>21)lp.height=36;content.addView(b,lp);return b;
    }
    private int navPage(){return routes.tab(page);}
    private void switchPage(int target){
        if(target==page)return;
        stopPtt(null);
        if(page==PTT&&learning)learning=false;
        if(page==IMPORT)pendingImport=null;
        if(target!=LAN&&target!=DISCOVER&&target!=PTT&&lan==null)closeDiscovery();
        page=target;render();
    }
    private void go(int target){routes.enter(page,target);switchPage(target);focusContent();}
    private void focusTag(Object tag){
        View target=tag==null?null:root.findViewWithTag(tag);
        if(target!=null&&target.getParent()==content&&target.isFocusable())selectControl(target);else focusContent();
    }
    private void redrawKeepingFocus(){
        int nav=navSelection;Object tag=controlSelection==null?null:controlSelection.getTag();
        render();if(nav>=0)focusNav(nav);else focusTag(tag);
    }
    private void returnPage(){
        int parent=routes.parent(page);if(parent<0){focusContent();return;}
        String tag=routes.returnTag(page);switchPage(parent);focusTag(tag);
    }
    private void cancelLearning(){learning=false;switchPage(AJUST);focusTag("learn");}
    private void togglePreference(String key,boolean defaultValue,String tag,String label){
        boolean value=!prefs.getBoolean(key,defaultValue);prefs.edit().putBoolean(key,value).apply();
        View v=root.findViewWithTag(tag);if(v instanceof Button){((Button)v).setText(label+(value?"SIM":"NÃO"));selectControl(v);}
    }
    private void render(){
        finishNativeEdit(false);credentialStatus=null;telemetry=null;status=null;event=null;meter=null;lanStatus=null;bmStatus=null;bmBadge=null;pttBtn=null;rxCallView=null;rxDetailView=null;appLabel=null;lastControl=null;shownPercent=0;lastPttVisual="";navSelection=-1;controlSelection=null;
        if(page==DMR)getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(BG);
        setContentView(root);
        if(!small()&&Build.VERSION.SDK_INT>=35){
            root.setOnApplyWindowInsetsListener((view,insets)->{view.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());return insets;});
            root.requestApplyInsets();
        }
        String[] titles={"PHB DMR","Rádio / Rede","Apps","Ajustes","Diagnóstico","Conta BM","LAN direta","Talkgroups","Perfil ADB","Buscar rádios"};
        heading=small()?titles[page]:"PHB DMR 1.0 — "+titles[page];
        top=text(heading,small()?11:16,ACCENT,true);font(top,11,16);top.setBackgroundColor(NAV_PANEL);
        top.setSingleLine(true);top.setEllipsize(android.text.TextUtils.TruncateAt.END);top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(3),0,dp(3),0);root.addView(top,new LinearLayout.LayoutParams(-1,small()?12:dp(26)));
        telemetry=text("",10,MUTED,true);telemetry.setTag("status-telemetry");font(telemetry,10,13);
        telemetry.setSingleLine(true);telemetry.setGravity(Gravity.CENTER_VERTICAL|Gravity.LEFT);telemetry.setPadding(unit(3),0,unit(3),0);
        root.addView(telemetry,new LinearLayout.LayoutParams(-1,small()?10:dp(20)));refreshTelemetry();
        if(page==DMR){
            bmBadge=text("",13,AMBER,true);bmBadge.setTag("bm-badge");bmBadge.setSingleLine(true);
            bmBadge.setEllipsize(android.text.TextUtils.TruncateAt.END);
            root.addView(bmBadge,new LinearLayout.LayoutParams(-1,small()?14:dp(22)));
        }
        scroll=new ScrollView(this);scroll.setTag("content-scroll");scroll.setFillViewport(false);
        scroll.setFocusable(false);content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);content.setPadding(unit(3),small()&&page==PTT?0:unit(1),unit(3),small()&&page==PTT?0:unit(1));scroll.addView(content);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        if(page==PTT)home();else if(page==RADIO)radio();else if(page==APPS)apps();else if(page==AJUST)settings();else if(page==DIAG)diag();else if(page==DMR)profile();else if(page==TG)talkgroups();else if(page==IMPORT)importPage();else if(page==DISCOVER)discoveryPage();else lanPage();
        LinearLayout nav=new LinearLayout(this);nav.setTag("bottom-nav");nav.setOrientation(LinearLayout.HORIZONTAL);nav.setGravity(Gravity.CENTER_VERTICAL);nav.setBackgroundColor(NAV_PANEL);
        String[] labels=navLabels;
        String[] descriptions={"Tela PTT","Rádio e rede","Aplicativos","Ajustes"};
        int h=small()?20:dp(42);
        for(int x=0;x<labels.length;x++){
            final int i=x;Button b=button(labels[x],()->go(i));b.setTag("nav:"+x);b.setContentDescription(descriptions[x]);b.setSingleLine(true);
            font(b,12,13);b.setTypeface(null,Typeface.BOLD);b.setPadding(0,0,0,0);b.setBackground(focusBg(x==navPage()?READY_PANEL:NAV_PANEL));b.setTextColor(x==navPage()?ACCENT:INK);b.setSelected(x==navPage());
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,1);lp.setMargins(unit(1),0,unit(1),0);nav.addView(b,lp);navButtons[x]=b;
        }
        root.addView(nav,new LinearLayout.LayoutParams(-1,h));
        for(int x=0;x<4;x++){
            navButtons[x].setNextFocusLeftId(navButtons[(x+3)%4].getId());
            navButtons[x].setNextFocusRightId(navButtons[(x+1)%4].getId());
        }
        View first=null,last=null;
        for(int x=0;x<content.getChildCount();x++){
            View v=content.getChildAt(x);
            if(v.isFocusable()){
                if(v.getId()==View.NO_ID)v.setId(View.generateViewId());
                v.setOnFocusChangeListener((view,focused)->{if(focused&&!movingFocus){if(view!=pttBtn&&okPttKey>=0&&pttHeld)stopPtt(null);if(controlSelection!=null)controlSelection.setActivated(false);navSelection=-1;controlSelection=view;view.setActivated(true);for(int n=0;n<4;n++){navButtons[n].setActivated(false);navButtons[n].setTextColor(n==navPage()?ACCENT:INK);}top.setText(heading);}});
                if(first==null)first=v;
                if(last!=null){last.setNextFocusDownId(v.getId());v.setNextFocusUpId(last.getId());}
                last=v;
            }
        }
        if(first!=null)for(Button navBtn:navButtons)navBtn.setNextFocusUpId(first.getId());
        if(last!=null)last.setNextFocusDownId(navButtons[navPage()].getId());
        if(first!=null)first.setNextFocusUpId(navButtons[navPage()].getId());
        if(!root.isInTouchMode()){if(page==PTT)focusContent();else focusNav(navPage());}else {controlSelection=null;navSelection=-1;}
        refreshStatus();
    }
    private void focusNav(int i){
        if(i<0||i>=4||navButtons[i]==null)return;
        if(okPttKey>=0&&pttHeld)stopPtt(null);
        if(controlSelection!=null){lastControl=controlSelection;controlSelection.setActivated(false);}
        controlSelection=null;navSelection=i;
        for(int x=0;x<4;x++){
            if(navButtons[x]!=null){navButtons[x].setActivated(x==i);navButtons[x].setTextColor(x==i?Color.WHITE:(x==navPage()?ACCENT:INK));}
        }
        top.setText("MENU > "+navLabels[i]+" • OK");
        movingFocus=true;try{navButtons[i].requestFocusFromTouch();}finally{movingFocus=false;}
    }
    private int navFocus(){return navSelection;}
    private void selectControl(View v){
        if(v==null)return;
        if(v!=pttBtn&&okPttKey>=0&&pttHeld)stopPtt(null);
        if(controlSelection!=null)controlSelection.setActivated(false);
        navSelection=-1;controlSelection=v;v.setActivated(true);
        for(int x=0;x<4;x++)if(navButtons[x]!=null){navButtons[x].setActivated(false);navButtons[x].setTextColor(x==navPage()?ACCENT:INK);}
        top.setText(heading);
        movingFocus=true;try{v.requestFocusFromTouch();}finally{movingFocus=false;}
        if(v.getParent()==content)scroll.post(()->{if(controlSelection==v&&v.getParent()==content){int y=scroll.getScrollY(),h=scroll.getHeight();if(v==pttBtn)y=0;else if(v.getTop()<y)y=v.getTop();else if(h>0&&v.getBottom()>y+h)y=v.getBottom()-h;scroll.scrollTo(0,Math.max(0,y));}});
    }
    private boolean focusContent(){
        for(int i=0;i<content.getChildCount();i++){View v=content.getChildAt(i);if(v.isFocusable()){selectControl(v);return true;}}
        return false;
    }
    private boolean focusLastContent(){
        for(int i=content.getChildCount()-1;i>=0;i--){View v=content.getChildAt(i);if(v.isFocusable()){selectControl(v);return true;}}
        return false;
    }
    private boolean restoreContent(){
        if(lastControl!=null&&lastControl.getParent()==content&&lastControl.isFocusable()){selectControl(lastControl);return true;}
        return focusContent();
    }
    private String netStatus(){
        try{ConnectivityManager m=(ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);NetworkInfo n=m==null?null:m.getActiveNetworkInfo();
            if(n==null||!n.isConnected())return "Sem rede";
            return (n.getType()==ConnectivityManager.TYPE_WIFI?"Wi-Fi":n.getType()==ConnectivityManager.TYPE_MOBILE?"Dados":n.getTypeName());
        }catch(Exception e){return "Rede indisponível";}
    }
    private void refreshTelemetry(){
        if(foreground&&lanRequested){
            LanNetwork current=lanNetwork();
            if(lan!=null&&(current==null||!lan.localIp.equals(current.ip)||!lan.isRunning())){
                stopPtt(null);closeDiscovery();stopLanSocket();
                linkState="LAN: rede mudou";refreshStatus();
            }
            if(lan==null&&android.os.SystemClock.elapsedRealtime()>=nextLanRetry)connectLan(false);
            else if(lan!=null&&current!=null&&(discovery==null||!discovery.isRunning())){
                try{startDiscovery(current,requestedPort);}catch(Exception e){discoveryState="Busca: "+e.getClass().getSimpleName();}
            }
        }else if(discovery!=null&&!discovery.localIp.equals(wifiIp())){closeDiscovery();if(page==DISCOVER)discoveryState="Wi-Fi mudou. Busque novamente.";}
        if(telemetry==null)return;
        String network="Sem rede", battery="Bat --";
        try{
            ConnectivityManager m=(ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);
            NetworkInfo n=m==null?null:m.getActiveNetworkInfo();
            if(n!=null&&n.isConnected()){
                if(n.getType()==ConnectivityManager.TYPE_WIFI){
                    network="Wi-Fi";
                    WifiManager w=(WifiManager)getApplicationContext().getSystemService(WIFI_SERVICE);
                    if(w!=null&&w.getConnectionInfo()!=null){int rssi=w.getConnectionInfo().getRssi();if(rssi>-127&&rssi<0)network+=" "+(WifiManager.calculateSignalLevel(rssi,4)+1)+"/4";}
                }else if(n.getType()==ConnectivityManager.TYPE_MOBILE){
                    String subtype=n.getSubtypeName();network="Dados"+(subtype==null||subtype.isEmpty()?"":" "+subtype);
                }else network=n.getTypeName();
            }
        }catch(Exception ignored){}
        try{
            Intent b=registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if(b!=null){int level=b.getIntExtra(BatteryManager.EXTRA_LEVEL,-1),scale=b.getIntExtra(BatteryManager.EXTRA_SCALE,-1);
                if(level>=0&&scale>0)battery="Bat "+(level*100/scale)+"%";
                int plug=b.getIntExtra(BatteryManager.EXTRA_PLUGGED,0);if(plug!=0)battery+="+";
            }
        }catch(Exception ignored){}
        telemetry.setText(network+" | "+battery);
    }
    private String bmHeadline(){
        if(bmReady)return "BM conectado";
        if(BmService.active()||bmPending)return bmState.contains("nova tentativa")?"BM reconectando":"BM conectando";
        return "BM offline";
    }
    private void syncBm(){
        bmReady=BmService.ready();bmTraffic=BmService.traffic();
        String value=prefs.getString("bmLastState","");
        if(BmService.active())bmState=BmService.state();
        else if(!bmPending&&!value.isEmpty()&&!value.startsWith("BM conectado"))bmState=value;
        else if(!bmPending&&!value.isEmpty())bmState="BM offline: reconecte";
        refreshStatus();
    }
    private void reportBm(String message){
        BmService.record(this,message);bmState=message;refreshStatus();
    }
    private void showBmReport(){
        StringBuilder b=new StringBuilder("Estado: "+bmHeadline()+"\n"+bmState+"\n\n");
        b.append(BmService.voiceReport()).append("\n\n").append(prefs.getString("bmTrace",""));
        final String report=b.toString();
        new AlertDialog.Builder(this).setTitle("Diagnóstico BM/UDP").setMessage(report)
            .setNeutralButton("Copiar",(d,w)->{
                android.content.ClipboardManager clipboard=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
                if(clipboard!=null)clipboard.setPrimaryClip(ClipData.newPlainText("Diagnóstico BM",report));
            }).setPositiveButton("OK",null).show();
    }
    private String pttLabel(){
        if(BmService.locked())return "TX BLOQUEADO";
        if(lanRequested||lan!=null)return lan!=null&&lan.receiving()&&!pttHeld?"RX LAN":"SEGURE PTT LAN";
        if(BmService.transmitting())return "TX DMR";
        if(BmService.captureActive())return "PREPARANDO";
        if(BmService.receiving())return "RX • AGUARDE";
        if(BmService.canTx())return BmService.echoTarget()>0?"PTT ECO "+BmService.echoTarget():BmService.privateTarget()>0?"PTT PRIVADO":"SEGURE PTT";
        return BmService.active()?"AGUARDE":"TESTE MIC";
    }
    private static void updateText(TextView v,String value){if(v!=null&&!value.contentEquals(v.getText()))v.setText(value);}
    private static String levelLabel(int db){int bars=Math.max(0,Math.min(6,(db+60)/10));StringBuilder b=new StringBuilder();for(int i=0;i<6;i++)b.append(i<bars?'▮':'·');return b+" "+db+"dBFS";}
    private String modulationLabel(String tag,int percent,long seconds){
        percent=Math.max(0,Math.min(100,percent));
        shownPercent=percent>=shownPercent?percent:Math.max(percent,(int)(shownPercent*0.6));
        int bars=Math.round(shownPercent*6/100f);StringBuilder b=new StringBuilder();
        for(int i=0;i<6;i++)b.append(i<bars?'▮':'·');
        return tag+" "+b+" "+shownPercent+"% "+Math.max(0,seconds)+"s";
    }
    private void refreshIdentity(String display){
        if(rxCallView==null)return;
        boolean lanRx=lan!=null&&lan.receiving()&&!pttHeld;
        if(lanRx){
            updateText(rxCallView,lan.speakerLabel());rxCallView.setTextColor(Color.WHITE);rxCallView.setBackground(panelBg(RX_PANEL,RX_GREEN));if(rxDetailView!=null)rxDetailView.setTextColor(RX_GREEN);
            if(rxDetailView!=null)updateText(rxDetailView,"RX LAN • "+linkState);
            return;
        }
        if(BmService.transmitting()||BmService.captureActive()){
            String own=prefs.getString("callsign","");int ownId=prefs.getInt("id",0);
            updateText(rxCallView,own.isEmpty()?"TX":own);rxCallView.setTextColor(Color.WHITE);rxCallView.setBackground(panelBg(TX_PANEL,TX_RED));if(rxDetailView!=null)rxDetailView.setTextColor(AMBER);
            if(rxDetailView!=null)updateText(rxDetailView,"TX • ID "+ownId+" • TG "+BmService.activeTg());
            return;
        }
        if(BmService.receiving()||BmService.hasContact()){
            int source=BmService.rxSource();String call=BmService.rxCall();String name=BmService.rxName();
            boolean last=!BmService.receiving()&&BmService.contactIsLast();
            updateText(rxCallView,!call.isEmpty()?call:(source>0?"ID "+source:"RX…"));
            rxCallView.setTextColor(BmService.receiving()?Color.WHITE:ACCENT);
            rxCallView.setBackground(panelBg(BmService.receiving()?RX_PANEL:PANEL,BmService.receiving()?RX_GREEN:IDLE_BORDER));
            if(rxDetailView!=null)rxDetailView.setTextColor(BmService.receiving()?RX_GREEN:MUTED);
            if(rxDetailView!=null){
                StringBuilder d=new StringBuilder();
                if(last)d.append("Último • ");
                if(!call.isEmpty()&&source>0)d.append("ID ").append(source).append(" • ");
                if(!name.isEmpty())d.append(name).append(" • ");
                d.append(BmService.rxGroup()?"TG ":"ID ").append(BmService.rxDest());
                updateText(rxDetailView,d.toString());
            }
            return;
        }
        String own=prefs.getString("callsign","");
        updateText(rxCallView,!own.isEmpty()?own:"DMR");
        rxCallView.setTextColor(ACCENT);rxCallView.setBackground(panelBg(PANEL,IDLE_BORDER));
        if(rxDetailView!=null)rxDetailView.setTextColor(MUTED);
        if(rxDetailView!=null)updateText(rxDetailView,display);
    }
    private void refreshStatus(){
        boolean measure=foreground&&page==PTT&&prefs.getBoolean("audioMeter",true)&&!prefs.getBoolean("ecoUi",false);
        BmService.meterVisible(measure);if(lan!=null)lan.meter(measure);
        String display=bmState;
        if(bmReady){
            display="TG "+BmService.activeTg()+" • "+(!BmService.voiceAvailable()?"codec indisponível":BmService.transmitting()?"TX":BmService.receiving()?"RX voz":BmService.subscribed()?"escutando":"aguarde TG");
            if(bmState.contains("TG recusado"))display="TG recusado";
            if(BmService.transmitting())display="TX "+prefs.getString("callsign","")+" • "+prefs.getInt("id",0);
            else if(!bmTraffic.isEmpty()&&BmService.receiving())display=bmTraffic.replace('\n',' ');
            else if(BmService.echoTarget()>0)display=BmService.echoSummary();
            else if(BmService.privateTarget()>0)display="Privado: ID "+BmService.privateTarget();
        }
        if(status!=null)updateText(status,lanRequested||lan!=null?(lan!=null&&lan.receiving()?"RX LAN • "+lan.speakerLabel()+"\n"+linkState:linkState):display);
        refreshIdentity(lanRequested||lan!=null?linkState:display);
        if(bmStatus!=null)updateText(bmStatus,bmState+(bmTraffic.isEmpty()?"":"\n"+bmTraffic));
        if(bmBadge!=null){
            bmBadge.setText(bmReady?(BmService.voiceAvailable()?"BM conectado • AMBE":"BM conectado • sem codec"):bmState);
            bmBadge.setTextColor(bmReady?ACCENT:AMBER);
        }
        if(lanStatus!=null)lanStatus.setText(linkState);
        View modeLabel=root==null?null:root.findViewWithTag("mode-label");
        if(modeLabel instanceof TextView){
            String title=lanRequested||lan!=null?"LAN direta":bmHeadline();
            if(bmReady&&!lanRequested&&lan==null){
                if(BmService.echoTarget()>0)title="BM • ECO "+BmService.echoTarget();
                else if(BmService.privateTarget()>0&&!BmService.receiving())title="PRIVADO "+BmService.privateTarget();
                else if(BmService.receiving()&&!BmService.trafficDestination().isEmpty())title="BM RX • "+BmService.trafficDestination();
                else if(BmService.subscribed())title="BM • TG "+BmService.activeTg();
            }
            TextView mode=(TextView)modeLabel;updateText(mode,title);
            mode.setTextColor(BmService.transmitting()?INK:BmService.receiving()?RX_GREEN:bmReady?ACCENT:AMBER);
        }
        if(pttBtn!=null){
            boolean bm=BmService.active()&&!lanRequested;
            if(bm&&pttHeld&&!BmService.captureActive()&&!BmService.transmitting())stopPtt(null);
            boolean sending=bm?BmService.transmitting():pttHeld;
            boolean preparing=bm&&BmService.captureActive()&&!sending;
            boolean receiving=!sending&&(bm?BmService.receiving():lan!=null&&lan.receiving());
            String visual=sending?"tx":preparing?"wait":receiving?"rx":bm&&BmService.canTx()?"ready":"idle";
            if(!visual.equals(lastPttVisual)){
                lastPttVisual=visual;
                int surface=sending?TX_PANEL:preparing?PANEL:receiving?RX_PANEL:visual.equals("ready")?READY_PANEL:PANEL;
                pttBtn.setBackground(focusBg(surface));
                pttBtn.setTextColor(sending?TX_RED:receiving?RX_GREEN:preparing?AMBER:ACCENT);
            }
            if(bm||!pttHeld)updateText(pttBtn,pttLabel());
            if(meter!=null){
                boolean enabled=prefs.getBoolean("audioMeter",true)&&!prefs.getBoolean("ecoUi",false);
                if(sending||preparing)updateText(meter,enabled?modulationLabel("MOD TX",BmService.txPercent(),BmService.callSeconds()):"TX "+BmService.callSeconds()+"s");
                else if(receiving&&bm)updateText(meter,enabled?modulationLabel("MOD RX",BmService.rxPercent(),BmService.callSeconds()):"RX "+BmService.callSeconds()+"s");
                else if(receiving&&lan!=null){if(lanRxStart<=0)lanRxStart=android.os.SystemClock.elapsedRealtime();updateText(meter,measure?modulationLabel("MOD RX",Math.max(0,Math.min(100,(lan.level()+60)*100/60)),(android.os.SystemClock.elapsedRealtime()-lanRxStart)/1000):"RX LAN "+((android.os.SystemClock.elapsedRealtime()-lanRxStart)/1000)+"s");}
                else {shownPercent=0;lanRxStart=0;updateText(meter,BmService.locked()?"TX bloqueado":BmService.nativeMode()?"PTT nativo ativo":"MOD ·········· 0%");}
                meter.setTextColor(receiving?RX_GREEN:sending?TX_RED:preparing?AMBER:MUTED);meter.setBackground(panelBg(receiving?RX_PANEL:sending?TX_PANEL:NAV_PANEL,receiving?RX_GREEN:sending?TX_RED:IDLE_BORDER));
            }
        }
    }
    private void home(){
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        String headline=lanRequested||lan!=null?"LAN direta":bmHeadline();
        TextView modeLabel=text(headline,small()?10:17,ACCENT,true);modeLabel.setTag("mode-label");modeLabel.setSingleLine(true);modeLabel.setGravity(Gravity.CENTER_VERTICAL|Gravity.LEFT);font(modeLabel,10,17);content.addView(modeLabel,small()?new LinearLayout.LayoutParams(-1,10):new LinearLayout.LayoutParams(-1,-2));
        rxCallView=text("DMR",small()?22:30,ACCENT,true);rxCallView.setTag("rx-call");font(rxCallView,22,30);rxCallView.setSingleLine(true);rxCallView.setEllipsize(android.text.TextUtils.TruncateAt.END);rxCallView.setGravity(Gravity.CENTER);rxCallView.setBackground(panelBg(PANEL,IDLE_BORDER));content.addView(rxCallView,small()?new LinearLayout.LayoutParams(-1,22):new LinearLayout.LayoutParams(-1,-2));
        rxDetailView=text("",small()?11:14,INK,true);rxDetailView.setTag("ptt-status");font(rxDetailView,11,14);rxDetailView.setSingleLine(true);rxDetailView.setEllipsize(android.text.TextUtils.TruncateAt.END);rxDetailView.setGravity(Gravity.CENTER_VERTICAL|Gravity.LEFT);content.addView(rxDetailView,small()?new LinearLayout.LayoutParams(-1,12):new LinearLayout.LayoutParams(-1,-2));
        status=rxDetailView;
        pttBtn=button(pttLabel(),null);pttBtn.setTag("ptt");font(pttBtn,15,21);pttBtn.setTextColor(ACCENT);
        pttBtn.setOnClickListener(v->toast("Segure PTT ou OK; solte para parar."));
        pttBtn.setOnTouchListener((v,e)->{
            if(e.getActionMasked()==MotionEvent.ACTION_DOWN){physicalHeld=true;pressPtt("PTT tela",true);return true;}
            if(e.getActionMasked()==MotionEvent.ACTION_UP||e.getActionMasked()==MotionEvent.ACTION_CANCEL){physicalHeld=false;timedOut=false;stopPtt("PTT solto");return true;}
            return true;
        });
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,small()?18:dp(64));lp.topMargin=small()?0:unit(1);content.addView(pttBtn,lp);
        meter=text("MOD ·········· 0%",small()?11:14,MUTED,true);meter.setTag("ptt-meter");font(meter,11,14);meter.setSingleLine(true);meter.setGravity(Gravity.CENTER_VERTICAL|Gravity.LEFT);meter.setBackground(panelBg(NAV_PANEL,IDLE_BORDER));meter.setPadding(unit(3),0,unit(3),0);content.addView(meter,small()?new LinearLayout.LayoutParams(-1,12):new LinearLayout.LayoutParams(-1,-2));
        appLabel=text("PHB DMR 1.0",small()?8:11,MUTED,false);appLabel.setTag("app-label");font(appLabel,8,11);appLabel.setSingleLine(true);appLabel.setGravity(Gravity.CENTER_VERTICAL|Gravity.RIGHT);content.addView(appLabel,small()?new LinearLayout.LayoutParams(-1,8):new LinearLayout.LayoutParams(-1,-2));
        event=text(learning?"Aperte PTT físico":"MENU: abas | OK: PTT",small()?13:12,MUTED,false);if(!small()||learning)content.addView(event);
        addButton("Detalhes / diagnóstico","ptt-details",()->go(DIAG));
        addButton("TG 724 Brasil","quick-tg-724",()->selectGroup(724));
        addButton("TG 72427 Piauí","quick-tg-piaui",()->selectGroup(72427));
        addButton("TG 268 Portugal","quick-tg-portugal",()->selectGroup(268));
        addButton("Histórico RX/TX","ptt-history",()->showRxHistory());
        if(learning)addButton("Cancelar aprendizado","cancel-learn",()->cancelLearning());
    }
    private void radio(){
        content.addView(text(netStatus(),small()?13:13,MUTED,false));
        addButton("Conta BrandMeister","dmr",()->go(DMR));
        addButton("Canais / TG","talkgroups",()->go(TG));
        addButton("Histórico RX/TX","rx-history",()->showRxHistory());
        addButton("Contatos favoritos / privado","private-contacts",()->contactMenu());
        addButton("Mensagens DMR (LAB)","radio-sms",()->messageMenu());
        addButton("Minha estação","station",()->stationPanel());
        addButton("Eco privado / Parrot","radio-echo",()->echoMenu());
        addButton("Wi-Fi","wifi",()->openSettings(Settings.ACTION_WIFI_SETTINGS));
        addButton("Dados móveis / rede","mobile",()->openSettings(Settings.ACTION_WIRELESS_SETTINGS));
        addButton("LAN rádio a rádio","lan",()->go(LAN));
        addButton("Diagnóstico","radio-diag",()->go(DIAG));
    }
    private EditText field(String label,String value,int type,String tag){
        TextView l=text(label,small()?10:13,MUTED,true);content.addView(l);
        EditText e=new EditText(this);e.setTag(tag);e.setSingleLine(true);font(e,15,16);e.setId(View.generateViewId());e.setTextColor(INK);e.setInputType(type);font(e,15,16);e.setText(value);
        e.setFocusableInTouchMode(true);e.setImeOptions(EditorInfo.IME_ACTION_DONE|EditorInfo.IME_FLAG_NO_EXTRACT_UI);e.setOnEditorActionListener((v,action,event)->{if(nativeEditing==e&&(action==EditorInfo.IME_ACTION_DONE||action==EditorInfo.IME_NULL)){finishNativeEdit(true);return true;}return false;});e.setMinHeight(0);e.setMinimumHeight(0);e.setPadding(unit(3),unit(1),unit(3),unit(1));content.addView(e,new LinearLayout.LayoutParams(-1,compactHeight(5,43)));return e;
    }
    private void profile(){
        int str=InputType.TYPE_CLASS_TEXT,num=InputType.TYPE_CLASS_NUMBER;
        bmStatus=text(bmState,14,ACCENT,true);bmStatus.setTag("bm-status");content.addView(bmStatus);
        content.addView(text("ODTP • AMBE+2",13,ACCENT,true));
        final EditText call=field("Indicativo",prefs.getString("callsign",""),str|InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS,"callsign");
        final EditText id=field("ID DMR",prefs.contains("id")?""+prefs.getInt("id",0):"",num,"dmrid");
        final EditText pass=field("Senha hotspot","",str|InputType.TYPE_TEXT_VARIATION_PASSWORD|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS,"bm-password");
        pass.setSaveEnabled(false);pass.setFilters(new InputFilter[]{new InputFilter.LengthFilter(20)});
        Button reveal=addButton("Mostrar senha","show-password",null);
        credentialStatus=text("Senha não guardada",13,MUTED,false);credentialStatus.setTag("credential-status");content.addView(credentialStatus);
        Button rememberBtn=addButton("Lembrar senha: NÃO","remember-password",null);
        Button connect=addButton("Conectar BM","bm-connect",null);
        addButton("Ver diagnóstico BM","bm-report",()->showBmReport());
        addButton("Desconectar","bm-disconnect",()->{credentialOperation++;bmPending=false;closeBm("BM offline: desconectado pelo usuário");});
        final EditText host=field("Servidor",prefs.getString("host","7242.master.brandmeister.network"),str|InputType.TYPE_TEXT_VARIATION_URI,"host");
        final EditText port=field("Porta UDP",""+prefs.getInt("port",Odtp.PORT),num,"port");
        final EditText tg=field("TG preferido",""+prefs.getInt("tg",724),num,"tg");
        java.util.concurrent.Callable<Profile> read=()->new Profile(call.getText().toString(),Integer.parseInt(id.getText().toString()),host.getText().toString(),terminalPort(Integer.parseInt(port.getText().toString())),Integer.parseInt(tg.getText().toString()));
        final boolean[] remember={false};
        try{remember[0]=vault.hasFor(read.call());}catch(Exception ignored){}
        rememberBtn.setText(remember[0]?"Lembrar senha: SIM":"Lembrar senha: NÃO");
        if(remember[0]){credentialStatus.setText("Senha guardada");pass.setHint("Vazio usa a guardada");}
        reveal.setOnClickListener(v->{try{showOrHidePassword(read.call(),pass);}catch(Exception ex){if(pass.length()>0)setPasswordVisible(pass,pass.getTransformationMethod() instanceof PasswordTransformationMethod);else toast("Confira o perfil antes de mostrar a senha guardada.");}});
        rememberBtn.setOnClickListener(v->{
            if(credentialBusy){toast("Aguarde.");return;}
            remember[0]=!remember[0];rememberBtn.setText(remember[0]?"Lembrar senha: SIM":"Lembrar senha: NÃO");
            if(!remember[0]){vault.clear();pass.setHint("");credentialStatus.setText("Senha removida");}
            else credentialStatus.setText("Salve o perfil ou conecte");
        });
        addButton("Salvar perfil","save-profile",()->{
            try{if(credentialBusy){toast("Aguarde.");return;}Profile p=read.call();if(BmService.active())closeBm("BM offline: perfil salvo, conecte novamente");save(p);vault.clearIfMismatched(p);runCredentials(p,pass,remember[0],false);}
            catch(Exception ex){toast("Confira indicativo, ID, servidor, porta e TG.");}
        });
        connect.setOnClickListener(v->{
            try{
                if(credentialBusy||BmService.active()||bmPending){toast("Conexão em andamento; use Desconectar.");return;}
                Profile p=read.call();
                if(p.id<1000000||p.id>9999999){reportBm("Perfil: informe ID DMR de 7 dígitos");return;}
                if(!officialHost(p.host)){reportBm("Perfil: use host oficial brandmeister.network");return;}
                save(p);vault.clearIfMismatched(p);runCredentials(p,pass,remember[0],true);
            }catch(Exception e){reportBm("Perfil inválido: confira indicativo, ID, servidor, porta e TG");}
        });
        addButton("Testar DNS","dns",()->{
            String target=host.getText().toString().trim();
            if(!target.matches("[A-Za-z0-9.:-]{1,253}")){toast("Servidor inválido");return;}
            toast("Consultando DNS...");
            new Thread(()->{String result;
                try{result=InetAddress.getByName(target).getHostAddress();}catch(Exception ex){result="Não resolvido";}
                final String value=result;handler.post(()->toast("DNS: "+value+" (não é login DMR)"));
            },"DMR-DNS").start();
        });
        addButton("Voltar","bm-back",()->returnPage());
        content.addView(text("Mostrar senha exibe o texto temporariamente. A senha guardada permanece protegida. Conexão e recepção de voz em segundo plano. Desconecte para encerrar. Consulta de indicativos por ID público no RadioID.",13,MUTED,false));
    }
    private void setPasswordVisible(EditText pass,boolean visible){
        pass.setTransformationMethod(visible?null:PasswordTransformationMethod.getInstance());
        pass.setSelection(pass.length());
        if(root!=null){View v=root.findViewWithTag("show-password");if(v instanceof Button)((Button)v).setText(visible?"Ocultar senha":"Mostrar senha");}
    }
    private void showOrHidePassword(Profile p,EditText pass){
        if(!(pass.getTransformationMethod() instanceof PasswordTransformationMethod)){setPasswordVisible(pass,false);return;}
        if(pass.length()>0){setPasswordVisible(pass,true);return;}
        if(!vault.hasFor(p)){toast("Nenhuma senha guardada; digite a senha.");nativeEditor(pass);return;}
        if(credentialBusy){toast("Aguarde.");return;}
        credentialBusy=true;int generation=++credentialOperation;
        new Thread(()->{
            String secret=null,problem="";
            try{secret=vault.read(p);}catch(Exception ex){problem=CredentialVault.reason(ex);}
            final String value=secret,error=problem;
            handler.post(()->{
                credentialBusy=false;
                if(generation!=credentialOperation||!foreground||page!=DMR||root.findViewWithTag("bm-password")!=pass)return;
                if(validSecret(value)){pass.setText(value);setPasswordVisible(pass,true);selectControl(pass);}
                else{String msg="Senha não acessível"+(error.isEmpty()?"":": "+error);if(credentialStatus!=null)credentialStatus.setText(msg);toast(msg);}
            });
        },"DMR-show-secret").start();
    }
    private void runCredentials(Profile p,EditText pass,boolean remember,boolean connect){
        if(credentialBusy){toast("Aguarde.");return;}
        final String typed=pass.getText().toString();
        if(!typed.isEmpty()&&!validSecret(typed)){if(connect)reportBm("Senha: 1 a 20 caracteres ASCII sem espaços");else toast("Senha hotspot inválida.");return;}
        final boolean saved=vault.hasFor(p);
        if((connect||remember)&&typed.isEmpty()&&!saved){if(connect)reportBm("Senha Hotspot Security ausente");else toast("Digite a senha hotspot.");nativeEditor(pass);return;}
        if(!connect&&!remember){toast("Perfil salvo sem senha.");return;}
        if(!connect&&saved&&typed.isEmpty()){toast("Perfil e senha já guardados.");return;}
        credentialBusy=true;final int generation=++credentialOperation;
        if(connect){bmPending=true;reportBm("Preparando autenticação");}
        if(credentialStatus!=null)credentialStatus.setText("Aguarde...");
        new Thread(()->{
            String secret=typed, message="";boolean stored=saved;
            try{
                if(secret.isEmpty()&&connect)secret=vault.read(p);
                if(remember&&!typed.isEmpty()){
                    try{vault.store(p,typed);stored=true;message="Senha guardada";}
                    catch(Exception unavailable){stored=vault.hasFor(p);message="Senha NÃO salva: "+CredentialVault.reason(unavailable)+(stored?" (anterior mantida)":"");}
                }else if(saved)message="Senha guardada";
            }catch(Exception unavailable){stored=vault.hasFor(p);secret=null;message="Não consegui ler a senha: "+CredentialVault.reason(unavailable);}
            final String finalSecret=secret, feedback=message;final boolean finalStored=stored;
            handler.post(()->{
                credentialBusy=false;if(generation!=credentialOperation)return;
                boolean visible=page==DMR&&foreground&&!isFinishing()&&root.findViewWithTag("bm-password")==pass;
                if(visible){
                    if(credentialStatus!=null)credentialStatus.setText(feedback.isEmpty()?"Senha não guardada":feedback);
                    pass.setHint(finalStored?"Vazio usa a guardada":"");
                    if(!feedback.isEmpty())toast(feedback);
                }
                if(connect){
                    bmPending=false;
                    if(!foreground||isFinishing()){reportBm("Autenticação cancelada: app fora da tela");return;}
                    if(!validSecret(finalSecret)){reportBm("Senha não disponível: digite novamente");return;}
                    byte[] bytes=finalSecret.getBytes(StandardCharsets.US_ASCII);
                    try{if(visible)setPasswordVisible(pass,false);startBm(p,bytes);}
                    finally{Arrays.fill(bytes,(byte)0);}
                }
            });
        },"DMR-credential").start();
    }
    static boolean validSecret(String s){return s!=null&&s.matches("[!-~]{1,20}");}
    private void save(Profile p){prefs.edit().putString("callsign",p.callsign).putInt("id",p.id).putString("host",p.host).putInt("port",p.port).putInt("tg",p.talkgroup).apply();}
    private void startBm(Profile p,byte[] secret){
        if(UpdateManager.installBlocked(this)){reportBm("Finalize ou cancele a atualização antes de conectar");return;}
        if(!BmService.canStart()){reportBm("BM: aguarde encerramento anterior e tente novamente");return;}
        closeDiscovery();closeLan();bmPending=false;bmReady=false;bmTraffic="";
        try{BmService.start(this,p,secret);syncBm();
            if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)
                requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},725);
        }catch(RuntimeException e){reportBm("Não iniciou serviço BM: "+e.getClass().getSimpleName());}
    }
    private void closeBm(){closeBm("BM offline");}
    private void closeBm(String reason){
        bmPending=false;bmReady=false;bmTraffic="";
        BmService.stop(this,reason);
        if(!lanRequested)getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        syncBm();
    }
    private void talkgroups(){
        if(groups.isEmpty()){
            groups.put(724,"Brasil");groups.put(72427,"Piauí");groups.put(268,"Portugal");
            try{JSONObject saved=new JSONObject(prefs.getString("tgCache","{}"));
                TreeMap<Integer,String> cached=parseGroups(saved);if(!cached.isEmpty()){groups.putAll(cached);tgState="Lista offline ("+cached.size()+")";}
            }catch(Exception ignored){}
        }
        content.addView(text(tgState+" | TG "+prefs.getInt("tg",724),13,ACCENT,true));
        content.addView(text("API: "+apiState,small()?10:13,MUTED,false));
        addButton("TGs favoritos","tg-favorites",()->favoritesMenu());
        addButton("Eco privado / Parrot","tg-echo",()->echoMenu());
        addButton(tgLoading?"Consultando...":"Atualizar lista BM","tg-refresh",()->fetchGroups());
        EditText query=field("Buscar TG / nome",tgFilter,InputType.TYPE_CLASS_TEXT,"tg-filter");
        addButton("Buscar","tg-search",()->{tgFilter=query.getText().toString().trim();tgOffset=0;render();focusContent();});
        ArrayList<Map.Entry<Integer,String>> matches=new ArrayList<>();
        for(Map.Entry<Integer,String> item:groups.entrySet())if(tgFilter.isEmpty()||Integer.toString(item.getKey()).startsWith(tgFilter)||item.getValue().toLowerCase(Locale.ROOT).contains(tgFilter.toLowerCase(Locale.ROOT)))matches.add(item);
        if(tgOffset>=matches.size())tgOffset=0;
        for(int i=tgOffset;i<Math.min(tgOffset+8,matches.size());i++){
            final Map.Entry<Integer,String> item=matches.get(i);
            Button b=addButton(item.getKey()+" "+item.getValue(),"tg:"+item.getKey(),()->selectGroup(item.getKey()));b.setSingleLine(true);b.setEllipsize(android.text.TextUtils.TruncateAt.END);
        }
        if(matches.isEmpty())content.addView(text("Nenhum resultado. Edite TG na conta BM.",13,MUTED,false));
        if(tgOffset>0)addButton("Anteriores","tg-prev",()->{tgOffset=Math.max(0,tgOffset-8);render();focusContent();});
        if(tgOffset+8<matches.size())addButton("Próximos","tg-next",()->{tgOffset+=8;render();focusContent();});
        addButton("TG manual","tg-manual",()->manualGroup());
        addButton("Data e hora","tg-clock",()->openSettings(Settings.ACTION_DATE_SETTINGS));
        addButton("Lista oficial web","tg-web",()->{try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://brandmeister.network/?page=talkgroups")));}catch(Exception e){toast("Navegador indisponível");}});
        addButton("Voltar","tg-back",()->returnPage());
        content.addView(text("TG ativo: "+BmService.activeTg()+" | preferência "+prefs.getInt("tg",724)+". Troca BM reconecta sob confirmação.",13,MUTED,false));
    }
    private void selectGroup(int tg){
        if(tg==9990||tg==724997){toast("Use Eco privado, não TG de grupo.");return;}
        if(BmService.active()){
            new AlertDialog.Builder(this).setTitle("Trocar TG para "+tg)
                .setMessage("Reconectar a sessão atual sem nova senha? A transmissão ficará bloqueada até confirmar a inscrição.")
                .setNegativeButton("Cancelar",null).setPositiveButton("Trocar",(d,w)->{
                    if(BmService.changeTg(tg)){tgFilter=Integer.toString(tg);tgOffset=0;go(PTT);}
                    else toast("Aguarde fim de RX/TX; desbloqueie TX se necessário.");
                }).show();
        }else{prefs.edit().putInt("tg",tg).apply();tgFilter=Integer.toString(tg);tgOffset=0;render();focusContent();toast("TG salvo");}
    }
    private void showRxHistory(){
        ReceiveHistory history=new ReceiveHistory(this);JSONObject[] rows=history.rows();String[] labels=new String[rows.length];
        for(int i=0;i<rows.length;i++)labels[i]=ReceiveHistory.line(rows[i]);
        AlertDialog.Builder dialog=new AlertDialog.Builder(this).setTitle("Histórico RX/TX ("+rows.length+")");
        if(rows.length==0)dialog.setMessage("Nenhuma chamada registrada ainda.");
        else dialog.setItems(labels,(d,w)->{
            JSONObject row=rows[w];int id=row.optBoolean("tx")?(row.optBoolean("group")?0:row.optInt("dest")):row.optInt("source");
            AlertDialog.Builder details=new AlertDialog.Builder(this).setTitle("Contato").setMessage(labels[w]).setNegativeButton("Voltar",(x,y)->showRxHistory());
            if(id>=1000000&&id<=9999999)details.setPositiveButton("Favoritar",(x,y)->{saveContact(id);toast("Contato salvo");showRxHistory();});details.show();
        });
        dialog.setNegativeButton("Fechar",null).setPositiveButton("Atualizar",(d,w)->showRxHistory())
            .setNeutralButton("Opções",(d,w)->new AlertDialog.Builder(this).setTitle("Histórico")
            .setItems(new String[]{"Exportar CSV","Limpar","Limite de registros"},(x,y)->{
                if(y==0)exportDocument("dmr-historico.csv","text/csv",history.csv(),201);
                else if(y==1)new AlertDialog.Builder(this).setMessage("Apagar histórico local RX/TX?").setNegativeButton("Cancelar",(a,b)->showRxHistory()).setPositiveButton("Apagar",(a,b)->{history.clear();showRxHistory();}).show();
                else new AlertDialog.Builder(this).setTitle("Retenção por quantidade").setItems(new String[]{"50","100","200"},(a,b)->{prefs.edit().putInt("historyLimit",new int[]{50,100,200}[b]).apply();toast("Limite atualizado");showRxHistory();}).setNegativeButton("Voltar",(a,b)->showRxHistory()).show();
            }).setNegativeButton("Voltar",(x,y)->showRxHistory()).show()).show();
    }
    private LinkedHashSet<Integer> contacts(){
        LinkedHashSet<Integer> ids=new LinkedHashSet<>();
        for(String part:prefs.getString("contactFavorites","").split(","))try{int id=Integer.parseInt(part);if(id>=1000000&&id<=9999999&&ids.size()<32)ids.add(id);}catch(NumberFormatException ignored){}
        return ids;
    }
    private void storeContacts(Set<Integer> ids){StringBuilder b=new StringBuilder();for(int id:ids){if(b.length()>0)b.append(',');b.append(id);}prefs.edit().putString("contactFavorites",b.toString()).apply();}
    private void saveContact(int id){LinkedHashSet<Integer> ids=contacts();if(ids.size()<32||ids.contains(id)){ids.add(id);storeContacts(ids);}else toast("Limite de favoritos");}
    private void privateConfirm(int id){
        new AlertDialog.Builder(this).setTitle("Chamada privada LAB").setMessage("Destino ID "+id+". Só transmite ao segurar PTT. Compatibilidade depende do master.")
            .setNegativeButton("Voltar",(d,w)->contactMenu()).setPositiveButton("Selecionar",(d,w)->{if(BmService.setPrivateTarget(id))go(PTT);else{toast("Conecte ao BM e aguarde canal livre.");contactMenu();}}).show();
    }
    private void contactMenu(){
        final ArrayList<Integer> ids=new ArrayList<>(contacts());ArrayList<String> labels=new ArrayList<>();
        labels.add("Voltar ao TG normal");labels.add("Inserir ID privado");
        for(int id:ids)labels.add("ID "+id);
        new AlertDialog.Builder(this).setTitle("Contatos favoritos").setItems(labels.toArray(new String[0]),(d,w)->{
            if(w==0){if(BmService.setPrivateTarget(0))go(PTT);else toast("Canal ocupado ou offline");}
            else if(w==1){EditText id=new EditText(this);id.setInputType(InputType.TYPE_CLASS_NUMBER);id.setFilters(new InputFilter[]{new InputFilter.LengthFilter(7)});
                new AlertDialog.Builder(this).setTitle("ID DMR (7 dígitos)").setView(id).setNegativeButton("Voltar",(x,y)->contactMenu()).setPositiveButton("Confirmar",(x,y)->{
                    try{int n=Integer.parseInt(id.getText().toString());if(n<1000000||n>9999999)throw new NumberFormatException();privateConfirm(n);}catch(NumberFormatException e){toast("ID inválido");contactMenu();}
                }).show();
            }else{int id=ids.get(w-2);new AlertDialog.Builder(this).setTitle("ID "+id).setItems(new String[]{"Selecionar privado","Remover favorito"},(x,y)->{if(y==0)privateConfirm(id);else{LinkedHashSet<Integer> set=contacts();set.remove(id);storeContacts(set);contactMenu();}}).setNegativeButton("Voltar",(x,y)->contactMenu()).show();}
        }).setNegativeButton("Fechar",null).show();
    }
    private static final String[] QUICK_MESSAGES={"73 — Saudações","QSL — Recebido","QRV — Disponível","Estou na escuta","Seu áudio está bom","QRT — Encerrando"};
    private void messageMenu(){
        new AlertDialog.Builder(this).setTitle("Mensagens DMR — LAB")
            .setItems(new String[]{"Caixa de entrada (indisponível)","Criar rascunho rápido","Ver rascunhos"},(d,w)->{
                if(w==0)new AlertDialog.Builder(this).setTitle("Caixa de entrada").setMessage("Recepção SMS e ACK ainda não homologados. Nenhum pacote de texto é processado.").setPositiveButton("Voltar",(x,y)->messageMenu()).show();
                else if(w==1)new AlertDialog.Builder(this).setTitle("Mensagem pronta").setItems(QUICK_MESSAGES,(x,y)->{
                    final String text=QUICK_MESSAGES[y];EditText id=new EditText(this);id.setInputType(InputType.TYPE_CLASS_NUMBER);id.setFilters(new InputFilter[]{new InputFilter.LengthFilter(7)});
                    if(BmService.privateTarget()>0)id.setText(Integer.toString(BmService.privateTarget()));
                    new AlertDialog.Builder(this).setTitle("ID destinatário — rascunho").setView(id).setNegativeButton("Voltar",(a,b)->messageMenu()).setPositiveButton("Salvar local",(a,b)->{
                        try{int target=Integer.parseInt(id.getText().toString());if(target<1000000||target>9999999)throw new NumberFormatException();
                            org.json.JSONArray old=new org.json.JSONArray(prefs.getString("smsDrafts","[]")),drafts=new org.json.JSONArray();
                            drafts.put(new JSONObject().put("id",target).put("text",text));for(int i=0;i<Math.min(19,old.length());i++)if(old.optJSONObject(i)!=null)drafts.put(old.optJSONObject(i));
                            prefs.edit().putString("smsDrafts",drafts.toString()).apply();toast("Rascunho salvo. Não enviado.");messageMenu();
                        }catch(Exception e){toast("ID inválido");messageMenu();}
                    }).show();
                }).setNegativeButton("Voltar",(x,y)->messageMenu()).show();
                else try{org.json.JSONArray rows=new org.json.JSONArray(prefs.getString("smsDrafts","[]"));ArrayList<String> list=new ArrayList<>();for(int i=0;i<Math.min(20,rows.length());i++){JSONObject row=rows.optJSONObject(i);if(row!=null)list.add("ID "+row.optInt("id")+": "+row.optString("text")+" (não enviado)");}
                    AlertDialog.Builder drafts=new AlertDialog.Builder(this).setTitle("Rascunhos locais");if(list.isEmpty())drafts.setMessage("Nenhum rascunho");else drafts.setItems(list.toArray(new String[0]),(x,y)->toast("Envio indisponível até homologação SMS"));
                    drafts.setNegativeButton("Voltar",(x,y)->messageMenu()).setNeutralButton("Limpar",(x,y)->new AlertDialog.Builder(this).setMessage("Excluir todos os rascunhos?").setNegativeButton("Cancelar",null).setPositiveButton("Excluir",(a,b)->prefs.edit().remove("smsDrafts").apply()).show()).show();
                }catch(Exception e){toast("Rascunhos indisponíveis");}
            }).setNegativeButton("Fechar",null).show();
    }
    private void stationPanel(){
        android.app.ActivityManager.MemoryInfo memory=new android.app.ActivityManager.MemoryInfo();
        android.app.ActivityManager am=(android.app.ActivityManager)getSystemService(ACTIVITY_SERVICE);if(am!=null)am.getMemoryInfo(memory);
        android.os.Debug.MemoryInfo appMemory=new android.os.Debug.MemoryInfo();android.os.Debug.getMemoryInfo(appMemory);
        new AlertDialog.Builder(this).setTitle("Minha estação").setMessage(prefs.getString("callsign","–")+" • ID "+prefs.getInt("id",0)
            +"\nMaster "+prefs.getString("host","–")+"\nTG ativo "+BmService.activeTg()+" / preferido "+prefs.getInt("tg",724)
            +"\n"+BmService.stationStats()+"\nRAM app (PSS) "+appMemory.getTotalPss()/1024+" MB\nRAM disponível "+memory.availMem/1048576+" MB\n"+netStatus()+"\n"+BmService.voiceReport()).setPositiveButton("OK",null).show();
    }
    private String pendingExport;
    private void exportDocument(String filename,String mime,String data,int request){
        if(data==null)return;pendingExport=data;Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT).setType(mime).addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,filename);
        try{startActivityForResult(intent,request);}catch(RuntimeException e){pendingExport=null;toast("Seletor de arquivos indisponível");}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==201||request==202){String value=pendingExport;pendingExport=null;if(result==RESULT_OK&&data!=null&&data.getData()!=null&&value!=null)
            try(OutputStream out=getContentResolver().openOutputStream(data.getData())){if(out==null)throw new IOException();out.write(value.getBytes(StandardCharsets.UTF_8));toast("Arquivo exportado");}catch(Exception e){toast("Falha ao exportar");}}
        else if(request==203&&result==RESULT_OK&&data!=null&&data.getData()!=null)restoreProfile(data.getData());
    }
    private void backupProfile(){
        try{JSONObject o=new JSONObject().put("schema",1).put("callsign",prefs.getString("callsign","")).put("id",prefs.getInt("id",0)).put("host",prefs.getString("host",""))
            .put("port",prefs.getInt("port",Odtp.PORT)).put("tg",prefs.getInt("tg",724)).put("favorites",prefs.getString("tgFavorites","724,72427,268"))
            .put("contacts",prefs.getString("contactFavorites","")).put("audioMeter",prefs.getBoolean("audioMeter",true)).put("historyLimit",prefs.getInt("historyLimit",100));
            exportDocument("dmr-perfil.json","application/json",o.toString(2),202);
        }catch(Exception e){toast("Não foi possível exportar perfil");}
    }
    private void restoreProfile(Uri uri){
        if(BmService.active()||lanRequested||pttHeld){toast("Desconecte BM/LAN antes de restaurar.");return;}
        try(InputStream in=getContentResolver().openInputStream(uri);ByteArrayOutputStream out=new ByteArrayOutputStream()){
            if(in==null)throw new IOException();byte[] b=new byte[1024];int n;while((n=in.read(b))!=-1){if(out.size()+n>8192)throw new IOException();out.write(b,0,n);}
            JSONObject o=new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8));if(o.optInt("schema")!=1)throw new IOException();
            Profile p=new Profile(o.getString("callsign"),o.getInt("id"),o.getString("host"),terminalPort(o.getInt("port")),o.getInt("tg"));
            if(p.id<1000000||p.id>9999999||!officialHost(p.host))throw new IOException();
            String favorites=o.optString("favorites",""),contactList=o.optString("contacts","");
            if(favorites.length()>300||contactList.length()>300||!favorites.matches("[0-9,]*")||!contactList.matches("[0-9,]*"))throw new IOException();
            new AlertDialog.Builder(this).setTitle("Restaurar perfil?").setMessage(p.callsign+" • "+p.id+"\n"+p.host+"\nTG "+p.talkgroup+"\nSem senha e sem habilitar TX nativo automaticamente.")
                .setNegativeButton("Cancelar",null).setPositiveButton("Restaurar",(d,w)->{if(BmService.active()||lanRequested||pttHeld){toast("Desconecte primeiro");return;}save(p);vault.clearIfMismatched(p);
                    prefs.edit().putString("tgFavorites",favorites).putString("contactFavorites",contactList).putBoolean("audioMeter",o.optBoolean("audioMeter",true))
                        .putInt("historyLimit",Math.max(20,Math.min(200,o.optInt("historyLimit",100)))).apply();redrawKeepingFocus();toast("Perfil restaurado; confira a credencial.");}).show();
        }catch(Exception e){toast("Arquivo de perfil inválido");}
    }
    boolean updateIdle(){return foreground&&!bmPending&&!credentialBusy&&!BmService.active()&&!lanRequested&&!pttHeld&&!BmService.captureActive()&&!UpdateManager.installBlocked(this);}
    private void profileTools(){
        new AlertDialog.Builder(this).setTitle("Backup do perfil").setItems(new String[]{"Exportar (sem senha)","Restaurar"},(d,w)->{
            if(w==0)backupProfile();else try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("application/json").addCategory(Intent.CATEGORY_OPENABLE),203);}catch(RuntimeException e){toast("Seletor indisponível");}
        }).show();
    }
    private LinkedHashSet<Integer> favoriteGroups(){
        LinkedHashSet<Integer> out=new LinkedHashSet<>();
        for(String part:prefs.getString("tgFavorites","724,72427,268").split(",")){
            try{int id=Integer.parseInt(part);if(id>0&&id<=16777215&&out.size()<32)out.add(id);}catch(NumberFormatException ignored){}
        }
        return out;
    }
    private void saveFavorites(Set<Integer> favorites){
        StringBuilder out=new StringBuilder();for(int id:favorites){if(out.length()>0)out.append(',');out.append(id);}
        prefs.edit().putString("tgFavorites",out.toString()).apply();
    }
    private String favoriteName(int id){
        String name=groups.get(id);if(name==null)name=id==724?"Brasil":id==72427?"Piauí":id==268?"Portugal":"";
        return (id+" "+name).trim();
    }
    private void favoritesMenu(){
        LinkedHashSet<Integer> favorites=favoriteGroups();
        ArrayList<Integer> ids=new ArrayList<>(favorites);String[] labels=new String[ids.size()];
        for(int i=0;i<ids.size();i++)labels[i]=favoriteName(ids.get(i));
        int selected=prefs.getInt("tg",724);
        AlertDialog.Builder d=new AlertDialog.Builder(this).setTitle("TGs favoritos");
        if(ids.isEmpty())d.setMessage("Nenhum favorito. Adicione o TG salvo.");
        else d.setItems(labels,(x,w)->{
            int tg=ids.get(w);
            new AlertDialog.Builder(this).setTitle(favoriteName(tg))
                .setMessage("Selecionar TG. Se conectado, a troca é feita com reconexão confirmada.")
                .setNegativeButton("Voltar",(r,n)->favoritesMenu()).setNeutralButton("Remover",(r,n)->{favorites.remove(tg);saveFavorites(favorites);favoritesMenu();})
                .setPositiveButton("Selecionar",(r,n)->selectGroup(tg)).show();
        });
        d.setNegativeButton("Fechar",null).setPositiveButton("Adicionar "+selected,(x,w)->{
            if(favorites.size()<32||favorites.contains(selected)){favorites.add(selected);saveFavorites(favorites);toast("Favorito salvo");favoritesMenu();}
            else toast("Limite de 32 favoritos");
        }).show();
    }
    private void echoMenu(){
        int current=BmService.echoTarget();
        if(current!=0){
            new AlertDialog.Builder(this).setTitle("Eco privado "+current)
                .setMessage("Voltar ao TG normal? Não transmite automaticamente.")
                .setNegativeButton("Cancelar",null).setPositiveButton("Voltar ao TG",(d,w)->{
                    if(BmService.setEchoTarget(0))refreshStatus();else toast("Aguarde fim de RX/TX e conexão.");
                }).show();return;
        }
        if(!BmService.ready()||lanRequested){toast("Conecte ao BM primeiro.");return;}
        final int[] targets={9990,724997};
        new AlertDialog.Builder(this).setTitle("Eco privado (LAB)")
            .setItems(new String[]{"9990 • Parrot","724997 • Eco Brasil"},(d,w)->new AlertDialog.Builder(this)
                .setTitle("Eco privado "+targets[w]).setMessage("Depende do master ODTP. Não é chamada em grupo. Só transmite ao segurar PTT. Volte a este menu para sair do eco.")
                .setNegativeButton("Cancelar",null).setPositiveButton("Ativar",(x,y)->{
                    if(BmService.setEchoTarget(targets[w]))go(PTT);else toast("Aguarde conexão, inscrição e fim de RX/TX.");
                }).show()).setNegativeButton("Fechar",null).show();
    }
    private static TreeMap<Integer,String> parseGroups(JSONObject json){
        TreeMap<Integer,String> out=new TreeMap<>();Iterator<String> it=json.keys();
        while(it.hasNext()&&out.size()<10000){
            String k=it.next();if(!k.matches("[0-9]{1,8}"))continue;
            int no=Integer.parseInt(k);Object name=json.opt(k);
            if(name instanceof JSONObject)name=((JSONObject)name).opt("name");
            if(no>0&&no<=16777215&&name instanceof String)out.put(no,((String)name).trim());
        }
        return out;
    }
    private void manualGroup(){
        EditText number=new EditText(this);number.setInputType(InputType.TYPE_CLASS_NUMBER);
        number.setFilters(new InputFilter[]{new InputFilter.LengthFilter(8)});
        number.setText(Integer.toString(prefs.getInt("tg",724)));
        AlertDialog d=new AlertDialog.Builder(this).setTitle("TG manual").setView(number)
            .setNegativeButton("Cancelar",null).setPositiveButton("Salvar",null).create();
        d.setOnShowListener(ignored->d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            try{int tg=Integer.parseInt(number.getText().toString().trim());
                if(tg<1||tg>16777215)throw new NumberFormatException();
                d.dismiss();selectGroup(tg);
            }catch(NumberFormatException e){number.setError("1 a 16777215");}
        }));
        d.show();
    }
    private JSONObject requestGroups(javax.net.ssl.SSLSocketFactory factory)throws Exception{
        HttpsURLConnection conn=(HttpsURLConnection)new URL(BmTls.ENDPOINT).openConnection();
        try{
            conn.setSSLSocketFactory(factory);
            // Use the HTTPS hostname verifier supplied by Android. Never permit redirects.
            conn.setConnectTimeout(10000);conn.setReadTimeout(10000);conn.setInstanceFollowRedirects(false);
            conn.setRequestProperty("Accept","application/json");conn.setRequestProperty("User-Agent","PHB-DMR/"+VERSION);
            int code=conn.getResponseCode();if(code!=200)throw new IOException("HTTP "+code);
            try(InputStream in=conn.getInputStream();ByteArrayOutputStream b=new ByteArrayOutputStream()){
                byte[] buf=new byte[4096];int n;
                while((n=in.read(buf))!=-1){if(b.size()+n>1024*1024)throw new IOException("Lista muito grande");b.write(buf,0,n);}
                return new JSONObject(new String(b.toByteArray(),StandardCharsets.UTF_8));
            }
        }finally{conn.disconnect();}
    }
    private void fetchGroups(){
        if(tgLoading)return;tgLoading=true;apiState="Consultando";redrawKeepingFocus();
        new Thread(()->{
            TreeMap<Integer,String> out=new TreeMap<>();String result="Lista vazia";
            try{
                JSONObject json;String trust="Android";
                try{json=requestGroups(BmTls.systemFactory());}
                catch(javax.net.ssl.SSLHandshakeException e){
                    if(!BmTls.canRetryWithRoots(e,Build.VERSION.SDK_INT))throw e;
                    try(InputStream x1=getResources().openRawResource(R.raw.isrg_root_x1);
                        InputStream x2=getResources().openRawResource(R.raw.isrg_root_x2)){
                        json=requestGroups(BmTls.isrgFactory(x1,x2));trust="ISRG";
                    }
                }
                out.putAll(parseGroups(json));
                if(!out.isEmpty()){
                    prefs.edit().putString("tgCache",json.toString()).putLong("tgCacheTime",System.currentTimeMillis()).apply();
                    result="HTTPS OK ("+trust+")";
                }
            }catch(org.json.JSONException e){result="Formato de lista inválido";}
            catch(IOException e){result=e.getMessage()!=null&&e.getMessage().startsWith("HTTP ")?e.getMessage():BmTls.failure(e);}
            catch(java.security.GeneralSecurityException e){result="TLS: provedor/CA indisponível";}
            catch(Exception e){result=e.getClass().getSimpleName();}
            final String outcome=result;
            handler.post(()->{tgLoading=false;apiState=outcome;
                if(!out.isEmpty()){groups.clear();groups.put(724,"Brasil");groups.put(72427,"Piauí");groups.put(268,"Portugal");groups.putAll(out);tgState="Lista BM ("+out.size()+")";}
                else tgState="Lista offline ("+groups.size()+")";
                tgOffset=0;if((page==TG||page==DIAG)&&!isFinishing()&&nativeEditing==null)redrawKeepingFocus();
            });
        },"BM-TG").start();
    }
    private LanNetwork lanNetwork(){
        return LanNetwork.find((WifiManager)getApplicationContext().getSystemService(WIFI_SERVICE));
    }
    private String wifiIp(){LanNetwork n=lanNetwork();return n==null?"":n.ip;}
    private void lanPage(){
        LanNetwork n=lanNetwork();
        content.addView(text("Seu IP: "+(n==null?"sem Wi-Fi/AP":n.ip+" / "+n.name),small()?10:14,ACCENT,true));
        lanStatus=text(linkState,small()?10:14,MUTED,false);content.addView(lanStatus);
        addButton("Ativar LAN automática","lan-auto",()->startLan("",LanLink.DEFAULT_PORT));
        addButton("Abrir Wi-Fi","lan-wifi",()->openSettings(Settings.ACTION_WIFI_SETTINGS));
        addButton("Abrir AP / roteador","lan-ap",()->openSettings(Settings.ACTION_WIRELESS_SETTINGS));
        Button scan=addButton("Buscar rádios","lan-scan",null);
        EditText peer=field("IP manual (opcional)",prefs.getString("lanPeer",""),InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI,"lan-peer");
        EditText port=field("Porta LAN",""+prefs.getInt("lanPort",LanLink.DEFAULT_PORT),InputType.TYPE_CLASS_NUMBER,"lan-port");
        scan.setOnClickListener(v->{try{int p=Integer.parseInt(port.getText().toString());if(!LanDiscoveryFrame.validAudioPort(p))throw new IllegalArgumentException();openDiscovery(p);}catch(Exception e){toast("Porta LAN inválida; 43791 é reservada à busca.");}});
        addButton("Ativar LAN manual","lan-start",()->{
            String address=peer.getText().toString().trim();
            try{if(!address.isEmpty())LanFrame.ipv4(address);int p=Integer.parseInt(port.getText().toString());if(!LanDiscoveryFrame.validAudioPort(p))throw new IllegalArgumentException();startLan(address,p);}
            catch(Exception ex){toast("Confira IPv4 e porta LAN (43791 reservada).");}
        });
        addButton("Desligar LAN","lan-stop",()->{closeDiscovery();closeLan();refreshStatus();});
        addFirmwarePttButton("lan-firmware");
        addButton("Ir ao PTT","lan-home",()->go(PTT));
        addButton("Voltar","lan-back",()->returnPage());
        content.addView(text("Ative a LAN automática em cada rádio. Wi-Fi ou AP na mesma sub-rede, inclusive sem internet. Voz local sem criptografia; use rede de confiança.",small()?10:13,MUTED,false));
    }
    private void acquireMulticast(){
        if(multicastLock!=null)return;
        try{WifiManager w=(WifiManager)getApplicationContext().getSystemService(WIFI_SERVICE);
            if(w!=null){multicastLock=w.createMulticastLock("PHB-DMR-LAN");multicastLock.setReferenceCounted(false);multicastLock.acquire();}
        }catch(Exception ignored){multicastLock=null;}
    }
    private void startDiscovery(LanNetwork n,int port)throws Exception{
        if(discovery!=null&&discovery.isRunning()&&discovery.localIp.equals(n.ip)&&discovery.prefix==n.prefix){discovery.setPort(port);return;}
        closeDiscovery();acquireMulticast();final int generation=++discoveryGeneration;
        discoveryState="Buscando rádios...";
        try{discovery=new LanDiscovery(n.ip,n.prefix,port,n.gateway,(peers,state)->handler.post(()->{
            if(generation!=discoveryGeneration||!foreground)return;
            boolean changed=!discovered.equals(peers)||!discoveryState.equals(state);
            discovered=peers;discoveryState=state;
            LanLink active=lan;if(active!=null)active.setPeers(peers);
            if(changed&&page==DISCOVER&&!isFinishing()){
                redrawKeepingFocus();
            }
        }));}catch(Exception e){closeDiscovery();throw e;}
    }
    private void openDiscovery(int port){
        try{
            LanNetwork n=lanNetwork();if(n==null)throw new IllegalStateException("Sem interface Wi-Fi/AP");
            if(lanRequested&&port!=requestedPort)throw new IllegalArgumentException("Desligue a LAN antes de mudar porta");
            startDiscovery(n,port);if(page==DISCOVER){render();focusContent();}else go(DISCOVER);
        }catch(Exception e){toast("Busca: "+e.getMessage());}
    }
    private void discoveryPage(){
        TextView line=text(discoveryState,13,ACCENT,true);line.setTag("discovery-state");content.addView(line);
        for(LanDiscoveryFrame.Peer peer:discovered){
            addButton(peer.ip+" : "+peer.port,"peer:"+peer.ip,()->{startLan("",LanLink.DEFAULT_PORT);});
        }
        if(discovered.isEmpty())content.addView(text("Ative LAN no outro rádio. Mesma Wi-Fi/AP.",13,MUTED,false));
        addButton("Ativar LAN automática","discover-auto",()->startLan("",LanLink.DEFAULT_PORT));
        addButton("Voltar / IP manual","discover-back",()->returnPage());
        addButton("Parar busca","discover-stop",()->{closeDiscovery();closeLan();returnPage();});
    }
    private void closeDiscovery(){
        discoveryGeneration++;LanDiscovery d=discovery;discovery=null;if(d!=null)d.close();
        if(multicastLock!=null){try{multicastLock.release();}catch(Exception ignored){}multicastLock=null;}
        discovered=Collections.emptyList();discoveryState="Busca desligada";
    }
    private void startLan(String peer,int port){
        if(UpdateManager.installBlocked(this)){toast("Finalize ou cancele a atualização antes de conectar");return;}
        if(bmPending){credentialOperation++;bmPending=false;reportBm("BM cancelado: modo LAN solicitado");}
        stopPtt(null);closeBm();closeDiscovery();stopLanSocket();lanRequested=true;requestedPeer=peer;requestedPort=port;
        prefs.edit().putString("lanPeer",peer).putInt("lanPort",port).apply();
        connectLan(true);go(PTT);
    }
    private void connectLan(boolean feedback){
        nextLanRetry=android.os.SystemClock.elapsedRealtime()+5000;
        LanNetwork n=lanNetwork();
        if(n==null){linkState="LAN: aguardando Wi-Fi/AP";refreshStatus();return;}
        int generation=++lanGeneration;
        try{
            lan=new LanLink(n.ip,n.prefix,requestedPeer,requestedPort,state->handler.post(()->{
                if(generation==lanGeneration&&lan!=null){linkState=state;refreshStatus();}
            }));
            linkState="LAN: buscando rádios";
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            try{startDiscovery(n,requestedPort);lan.setPeers(discovered);}
            catch(Exception e){linkState="LAN: busca falhou "+e.getClass().getSimpleName();}
        }catch(Exception ex){stopLanSocket();linkState="LAN: "+ex.getMessage();if(feedback)toast(linkState);}
        refreshStatus();
    }
    private void stopLanSocket(){
        lanGeneration++;LanLink active=lan;lan=null;if(active!=null)active.close();
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
    private void closeLan(){lanRequested=false;stopPtt(null);stopLanSocket();linkState="LAN desligada";refreshStatus();}
    private void apps(){
        Intent intent=new Intent(Intent.ACTION_MAIN);intent.addCategory(Intent.CATEGORY_LAUNCHER);PackageManager pm=getPackageManager();
        try{
            ArrayList<ResolveInfo> list=new ArrayList<>(pm.queryIntentActivities(intent,0));Collections.sort(list,new ResolveInfo.DisplayNameComparator(pm));int shown=0;
            for(final ResolveInfo r:list){
                if(r.activityInfo==null||r.activityInfo.packageName.equals(getPackageName()))continue;
                String label=r.loadLabel(pm).toString();shown++;
                addButton(label,"launch:"+r.activityInfo.packageName,()->{
                    try{Intent i=new Intent(Intent.ACTION_MAIN);i.addCategory(Intent.CATEGORY_LAUNCHER);i.setComponent(new ComponentName(r.activityInfo.packageName,r.activityInfo.name));startActivity(i);}
                    catch(Exception ex){toast("Não abriu: "+label);}
                });
            }
            if(shown==0)content.addView(text("Nenhum app lançável além deste.",small()?10:14,INK,false));
        }catch(Exception e){content.addView(text("Lista indisponível neste firmware.",small()?10:14,AMBER,false));}
        addButton("Configurações Android","apps-settings",()->openSettings(Settings.ACTION_SETTINGS));
    }
    private void addFirmwarePttButton(String tag){
        Button firmware=addButton(prefs.getBoolean("firmwarePtt",false)?"PTT LAN nativo: SIM":"PTT LAN nativo: NÃO",tag,null);
        firmware.setOnClickListener(v->{
            boolean enabled=prefs.getBoolean("firmwarePtt",false);
            if(enabled){prefs.edit().putBoolean("firmwarePtt",false).apply();firmware.setText("PTT LAN nativo: NÃO");}
            else if(!NativePttProfile.platformSenderSupported(this)){toast("Perfil L809 protegido indisponível; use Aprender PTT.");}
            else new AlertDialog.Builder(this).setTitle("PTT lateral LAN")
                .setMessage("Integração do L809 protegida pelo sistema. Somente LAN com tela PTT aberta; BM tem ajuste próprio.")
                .setNegativeButton("Cancelar",null).setPositiveButton("Ativar",(d,w)->{prefs.edit().putBoolean("firmwarePtt",true).apply();firmware.setText("PTT LAN nativo: SIM");}).show();
        });
    }
    private void addNativeBmPtt(){
        boolean enabled=prefs.getBoolean(NativePttProfile.PREF,false);
        Button nativeButton=addButton(enabled?"BM nativo: SIM":"BM nativo: NÃO","bm-native-ptt",null);
        nativeButton.setOnClickListener(v->{
            if(prefs.getBoolean(NativePttProfile.PREF,false)){
                prefs.edit().putBoolean(NativePttProfile.PREF,false).apply();BmService.nativeRelease();
                nativeButton.setText("BM nativo: NÃO");return;
            }
            if(!NativePttProfile.platformSenderSupported(this)){toast("Perfil L809/API22 protegido indisponível. Use PTT convencional.");return;}
            new AlertDialog.Builder(this).setTitle("PTT nativo • L809")
                .setMessage("Permite transmissão BM pelo botão lateral com tela apagada ou outro app aberto durante sessão ativa. Somente eventos protegidos do sistema; solte para parar. Limite: 60 s. Não habilita a LAN em segundo plano. LAB: teste de bancada obrigatório.")
                .setNegativeButton("Cancelar",null).setPositiveButton("Ativar",(d,w)->{
                    prefs.edit().putBoolean(NativePttProfile.PREF,true).apply();nativeButton.setText("BM nativo: SIM");
                    toast(BmService.nativeMode()?"PTT nativo ativo":"Ativo na próxima sessão compatível");
                }).show();
        });
    }
    private void showAbout(){
        new AlertDialog.Builder(this).setTitle("PHB DMR")
            .setMessage("PHB DMR\nCriador: Yuri Gomes Junior (PU8PYJ) • Parnaíba-PI\nGitHub: github.com/YuriPHB\nRepositório: github.com/YuriPHB/phb-dmr\nVersão 1.0 (código 21) • 21/12/2026\n\nTela RX: indicativo grande, ID, nome e TG de quem transmite, com modulação em %. Atualizações em Ajustes > Atualizações GitHub.\nCliente DMR independente para radioamadores. Não afiliado à BrandMeister. GPL-3.0-only. Uso autorizado; não utilizar como comunicação crítica.")
            .setNeutralButton("GitHub",(d,w)->{try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://github.com/YuriPHB/phb-dmr")));}catch(RuntimeException e){toast("Navegador indisponível");}})
            .setPositiveButton("OK",null).show();
    }
    private void settings(){
        addNativeBmPtt();
        addButton("Trava TX: "+(BmService.locked()?"SIM":"NÃO"),"tx-lock",()->{
            boolean next=!BmService.locked();if(next)stopPtt("TX bloqueado");prefs.edit().putBoolean("txLocked",next).apply();BmService.lock(next);View v=root.findViewWithTag("tx-lock");if(v instanceof Button){((Button)v).setText("Trava TX: "+(next?"SIM":"NÃO"));selectControl(v);}
        });
        addButton("Medidor: "+(prefs.getBoolean("audioMeter",true)?"SIM":"NÃO"),"meter-setting",()->togglePreference("audioMeter",true,"meter-setting","Medidor: "));
        addButton("Bip fim TX: "+(prefs.getBoolean("radioBips",false)?"SIM":"NÃO"),"beep-setting",()->togglePreference("radioBips",false,"beep-setting","Bip fim TX: "));
        addButton("Modo econômico: "+(prefs.getBoolean("ecoUi",false)?"SIM":"NÃO"),"eco-ui",()->togglePreference("ecoUi",false,"eco-ui","Modo econômico: "));
        addButton("Aviso de perda BM: "+(prefs.getBoolean("lossBip",false)?"SIM":"NÃO"),"loss-bip",()->togglePreference("lossBip",false,"loss-bip","Aviso de perda BM: "));
        addButton("Backup / restauração","profile-backup",()->profileTools());
        addButton("Atualizações GitHub","updater",()->UpdateManager.show(this));
        addButton("Teclado Android","keyboard-settings",()->openSettings(Settings.ACTION_INPUT_METHOD_SETTINGS));
        addButton("Wi-Fi","settings-wifi",()->openSettings(Settings.ACTION_WIFI_SETTINGS));
        addButton("Bluetooth","settings-bt",()->openSettings(Settings.ACTION_BLUETOOTH_SETTINGS));
        addButton("Ajustes Android","settings-system",()->openSettings(Settings.ACTION_SETTINGS));
        addButton("Escolher launcher","home-settings",()->openSettings(Settings.ACTION_HOME_SETTINGS));
        addFirmwarePttButton("settings-firmware");
        addButton("Aprender PTT","learn",()->{if(BmService.nativeMode()){toast("Desative BM nativo antes de aprender uma tecla.");return;}learning=true;go(PTT);});
        addButton("Esquecer PTT aprendido","reset-ptt",()->{stopPtt(null);prefs.edit().remove("pttKey").remove("pttScan").apply();learning=false;toast("PTT padrão: scan 216");});
        addButton("Diagnóstico","diag",()->go(DIAG));
        addButton("Sobre / considerações","about",()->showAbout());
    }
    private void diag(){
        StringBuilder b=new StringBuilder();
        b.append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append('\n');
        b.append("Android ").append(Build.VERSION.RELEASE).append(" API ").append(Build.VERSION.SDK_INT).append('\n');
        b.append(getResources().getDisplayMetrics().widthPixels).append('x').append(getResources().getDisplayMetrics().heightPixels).append(" / ").append(Build.CPU_ABI).append('\n');
        b.append("Scan PTT: ").append(prefs.getInt("pttScan",SCAN_PTT)).append('\n');
        b.append("PTT LAN protegido: ").append(registered?"disponível":"não registrado").append('\n');
        b.append("BM nativo: ").append(BmService.nativeMode()?"ATIVO":BmService.nativeAvailable()?"disponível/desativado":"indisponível ou offline").append('\n');
        b.append(netStatus()).append('\n').append("Wi-Fi IP: ").append(wifiIp()).append('\n')
            .append("LAN: ").append(linkState).append('\n')
            .append("BM/UDP: ").append(bmState).append('\n')
            .append("API HTTPS: ").append(apiState).append('\n')
            .append("Data: ").append(new java.text.SimpleDateFormat("dd/MM/yyyy HH:mm",Locale.ROOT).format(new Date()));
        long cached=prefs.getLong("tgCacheTime",0);
        if(cached>0)b.append('\n').append("Cache TG: ").append(new java.text.SimpleDateFormat("dd/MM/yyyy HH:mm",Locale.ROOT).format(new Date(cached)));
        content.addView(text(b.toString(),small()?10:13,INK,false));
        event=text("Pressione teclas para identificar",small()?10:13,ACCENT,true);content.addView(event);
        addButton("Data e hora","diag-clock",()->openSettings(Settings.ACTION_DATE_SETTINGS));
        addButton("Testar API BM","diag-api",()->go(TG));
        addButton("Ver diagnóstico BM","diag-bm",()->showBmReport());
        addButton("Voltar","diag-back",()->returnPage());
    }
    private void openSettings(String a){
        try{startActivity(new Intent(a));}
        catch(RuntimeException e){if(!Settings.ACTION_SETTINGS.equals(a)){toast("Atalho indisponível; abrindo Ajustes Android");openSettings(Settings.ACTION_SETTINGS);}else toast("Ajustes indisponíveis no firmware");}
    }
    private void beep(int tone,int ms){
        try{final ToneGenerator g=new ToneGenerator(AudioManager.STREAM_MUSIC,50);g.startTone(tone,ms);handler.postDelayed(g::release,ms+150);}catch(Exception ignored){}
    }
    private synchronized void pressPtt(String source,boolean explicit){
        if(UpdateManager.installBlocked(this)){if(explicit)toast("Atualização pendente");return;}
        if(BmService.locked()){toast("TX bloqueado");return;}
        if(timedOut||page!=PTT||!foreground)return;
        if(explicit&&lanRequested&&(lan==null||!lan.isReady())){toast("LAN: nenhum rádio online");return;}
        if(pttHeld)return;
        if(Build.VERSION.SDK_INT>=23&&checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO},7);
            toast("Autorize o microfone e pressione PTT novamente.");return;
        }
        if(explicit&&BmService.active()&&!lanRequested){
            if(!BmService.canTx()||!BmService.beginTx()){toast("BM: aguarde canal disponível e codec/mic.");return;}
            pttHeld=true;txRequested=true;lastPttVisual="";refreshStatus();
            return;
        }
        pttHeld=true;txRequested=explicit;handler.postDelayed(tot,TOT_MS);
        LanLink l=lan;if(l!=null)l.setTransmitting(explicit);
        if(pttBtn!=null){pttBtn.setBackground(focusBg(RED));pttBtn.setText(l!=null&&explicit?"PTT LAN":"PTT LOCAL");}
        if(event!=null)event.setText(source);
        beep(ToneGenerator.TONE_PROP_BEEP,90);startMicMeter();
    }
    private synchronized void stopPtt(String msg){
        BmService.endTx();
        if(!pttHeld)return;
        pttHeld=false;txRequested=false;handler.removeCallbacks(tot);micGeneration++;
        LanLink l=lan;if(l!=null)l.setTransmitting(false);
        AudioRecord rec=activeRecord;if(rec!=null)try{rec.stop();}catch(Exception ignored){}
        if(pttBtn!=null){lastPttVisual="";pttBtn.setBackground(focusBg(PANEL));pttBtn.setText(pttLabel());}
        if(meter!=null)meter.setText("Mic: —");
        if(event!=null&&msg!=null)event.setText(msg);
    }
    private void startMicMeter(){
        if(Build.VERSION.SDK_INT>=23&&checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO},7);
            if(meter!=null)meter.setText("Autorize o mic e aperte novamente");stopPtt(null);return;
        }
        final int generation=++micGeneration;
        final Thread previous=micThread;
        micThread=new Thread(()->{
            AudioRecord rec=null;
            try{
                if(previous!=null&&previous.isAlive()){previous.join(500);if(previous.isAlive())throw new IllegalStateException("mic ocupado");}
                if(generation!=micGeneration||!pttHeld)return;
                int rate=LanLink.RATE;
                for(int candidate:new int[]{8000,16000}){
                    try{
                        int min=AudioRecord.getMinBufferSize(candidate,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
                        if(min<=0)continue;
                        rec=new AudioRecord(MediaRecorder.AudioSource.MIC,candidate,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(min,1920));
                        if(rec.getState()==AudioRecord.STATE_INITIALIZED){rate=candidate;break;}
                        rec.release();rec=null;
                    }catch(RuntimeException ex){if(rec!=null)try{rec.release();}catch(Exception ignored){}rec=null;}
                }
                if(rec==null)throw new IllegalStateException("mic");
                if(generation!=micGeneration||!pttHeld)return;
                activeRecord=rec;rec.startRecording();short[] buf=new short[rate/50],downsample=new short[160];int iteration=0;
                while(generation==micGeneration&&pttHeld){
                    int n=rec.read(buf,0,buf.length);if(n<=0)break;
                    LanLink link=lan;if(link!=null&&txRequested){
                        if(rate==8000)link.audio(buf,n);
                        else{int m=n/2;for(int i=0;i<m;i++)downsample[i]=(short)(((int)buf[i*2]+buf[i*2+1])/2);link.audio(downsample,m);}
                    }
                    if(++iteration%5==0){long sum=0;for(int i=0;i<n;i++)sum+=(long)buf[i]*buf[i];final int pct=(int)Math.min(100,Math.sqrt(sum/n)/327.68);
                        handler.post(()->{if(meter!=null&&pttHeld&&generation==micGeneration)meter.setText("Mic: "+pct+"%");});}
                }
            }catch(Exception e){handler.post(()->{if(generation==micGeneration){stopPtt("Mic indisponível");if(meter!=null)meter.setText("Mic indisponível");}});}
            finally{if(rec!=null){if(activeRecord==rec)activeRecord=null;try{rec.stop();}catch(Exception ignored){}try{rec.release();}catch(Exception ignored){}}handler.post(()->{if(generation==micGeneration&&pttHeld)stopPtt("Mic encerrado");});}
        },"PHB-DMR-MIC");micThread.start();
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e){
        int code=e.getKeyCode(),scan=e.getScanCode();boolean down=e.getAction()==KeyEvent.ACTION_DOWN;
        if(page==DIAG&&event!=null)event.setText("key "+code+" scan "+scan+(down?" down":" up"));
        if(code==consumedLearningKey){
            if(!down){consumedLearningKey=-1;return true;}
            if(e.getRepeatCount()>0)return true;
            consumedLearningKey=-1;
        }
        // The key-up belongs to the press that started PTT, even if focus changes.
        if(code==okPttKey){
            if(!down){okPttKey=-1;physicalHeld=false;timedOut=false;stopPtt("PTT solto");return true;}
            if(e.getRepeatCount()>0)return true;
            okPttKey=-1;
        }
        if(learning&&down&&e.getRepeatCount()==0){
            if(scan==SCAN_SOS||code==KeyEvent.KEYCODE_BACK||code==KeyEvent.KEYCODE_MENU||code==KeyEvent.KEYCODE_HOME){consumedLearningKey=code;toast("Aprendizado cancelado");cancelLearning();return true;}
            // Do not learn navigation, keys with scan=0 or unrelated keyboard controls.
            if(scan>0&&code!=KeyEvent.KEYCODE_DPAD_LEFT&&code!=KeyEvent.KEYCODE_DPAD_RIGHT&&code!=KeyEvent.KEYCODE_DPAD_UP&&code!=KeyEvent.KEYCODE_DPAD_DOWN&&code!=KeyEvent.KEYCODE_DPAD_CENTER&&code!=KeyEvent.KEYCODE_ENTER){
                learning=false;consumedLearningKey=code;prefs.edit().putInt("pttScan",scan).putInt("pttKey",code).apply();toast("PTT aprendido: scan "+scan);render();return true;
            }
        }
        boolean pttScan=scan>0&&scan==prefs.getInt("pttScan",SCAN_PTT);
        if(pttScan&&BmService.nativeMode()){if(!down){physicalHeld=false;timedOut=false;BmService.nativeRelease();}return true;}
        if(pttScan){if(down&&e.getRepeatCount()==0){physicalHeld=true;pressPtt("PTT físico",true);}else if(!down){physicalHeld=false;timedOut=false;stopPtt("PTT solto");}return true;}
        // SOS is left to firmware (diagnostic text only).
        if(scan==SCAN_SOS)return super.dispatchKeyEvent(e);
        if(nativeEditing!=null){
            if(code==KeyEvent.KEYCODE_MENU){if(!down)finishNativeEdit(true);return true;}
            if(code==KeyEvent.KEYCODE_ENTER){if(!down)finishNativeEdit(true);return true;}
            // Let the installed IME and EditText handle regular keys and arrows.
            return super.dispatchKeyEvent(e);
        }
        int focus=navFocus();
        if(code==KeyEvent.KEYCODE_MENU){if(down&&e.getRepeatCount()==0){if(navFocus()>=0)restoreContent();else focusNav(navPage());}return true;}
        if(focus>=0&&code==KeyEvent.KEYCODE_DPAD_UP){if(down)focusLastContent();return true;}
        if(focus>=0&&(code==KeyEvent.KEYCODE_DPAD_DOWN||code==KeyEvent.KEYCODE_DPAD_LEFT||code==KeyEvent.KEYCODE_DPAD_RIGHT)){
            if(down)focusNav((focus+(code==KeyEvent.KEYCODE_DPAD_LEFT?3:1))%4);return true;
        }
        if(focus<0&&(code==KeyEvent.KEYCODE_DPAD_LEFT||code==KeyEvent.KEYCODE_DPAD_RIGHT)){
            if(down)focusNav((navPage()+(code==KeyEvent.KEYCODE_DPAD_RIGHT?1:3))%4);
            return true;
        }
        View focused=controlSelection!=null?controlSelection:getCurrentFocus();
        if(focus<0&&focused!=null&&(code==KeyEvent.KEYCODE_DPAD_UP||code==KeyEvent.KEYCODE_DPAD_DOWN)){
            int next=code==KeyEvent.KEYCODE_DPAD_UP?focused.getNextFocusUpId():focused.getNextFocusDownId();
            View target=root.findViewById(next);if(target!=null){if(down){if(target.getParent()==content)selectControl(target);else focusNav(navPage());}return true;}
        }
        if(focus<0&&focused instanceof EditText&&(code==KeyEvent.KEYCODE_DPAD_CENTER||code==KeyEvent.KEYCODE_ENTER)){if(!down)nativeEditor((EditText)focused);return true;}
        if(focus<0&&focused instanceof Button&&focused!=pttBtn&&(code==KeyEvent.KEYCODE_DPAD_CENTER||code==KeyEvent.KEYCODE_ENTER)){
            if(!down)focused.performClick();return true;
        }
        if(focus>=0&&(code==KeyEvent.KEYCODE_DPAD_CENTER||code==KeyEvent.KEYCODE_ENTER)){
            if(!down)navButtons[focus].performClick();return true;
        }
        if(page==PTT&&focused==pttBtn&&(code==KeyEvent.KEYCODE_DPAD_CENTER||code==KeyEvent.KEYCODE_ENTER)){
            if(down&&e.getRepeatCount()==0){okPttKey=code;physicalHeld=true;pressPtt("PTT OK",true);}
            else if(!down){physicalHeld=false;timedOut=false;stopPtt("PTT solto");}return true;
        }
        return super.dispatchKeyEvent(e);
    }
    private void nativeEditor(EditText field){
        selectControl(field);nativeEditing=field;
        // Do not replace the installed keyboard; let the current Android IME handle input.
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        getWindow().getDecorView().setSystemUiVisibility(0);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        field.setFocusableInTouchMode(true);field.requestFocus();field.setSelection(field.length());
        top.setText("Teclado Android");
        requestIme(field);
    }
    private void requestIme(EditText field){
        field.postDelayed(()->{
            if(nativeEditing!=field||!foreground||isFinishing())return;
            field.requestFocus();
            InputMethodManager imm=(InputMethodManager)getSystemService(INPUT_METHOD_SERVICE);
            if(imm!=null)imm.showSoftInput(field,InputMethodManager.SHOW_IMPLICIT);
        },150);
    }
    private void finishNativeEdit(boolean advance){
        EditText field=nativeEditing;if(field==null)return;nativeEditing=null;
        InputMethodManager imm=(InputMethodManager)getSystemService(INPUT_METHOD_SERVICE);
        if(imm!=null&&field.getWindowToken()!=null)imm.hideSoftInputFromWindow(field.getWindowToken(),0);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        configureScreen();
        if(advance&&root!=null){
            View next=root.findViewById(field.getNextFocusDownId());
            if(next!=null&&next.getParent()==content)selectControl(next);else selectControl(field);
        }
    }
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    @Override public void onBackPressed(){
        if(nativeEditing!=null){finishNativeEdit(true);return;}
        if(learning){cancelLearning();return;}
        if(page!=PTT){returnPage();return;}
        if(navSelection>=0){focusContent();return;}
        stopPtt(null);super.onBackPressed();
    }
}


