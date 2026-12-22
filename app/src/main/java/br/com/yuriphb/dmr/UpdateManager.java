// SPDX-License-Identifier: GPL-3.0-only
package br.com.yuriphb.dmr;
import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.os.Build;
import android.widget.Toast;
import br.com.yuriphb.dmr.core.BmTls;
import org.json.*;
import javax.net.ssl.HttpsURLConnection;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.cert.CertificateFactory;
import java.util.*;
import java.util.zip.ZipFile;

/** Manual GitHub release check; no resident thread. Manifest must be signed by the installed release key. */
final class UpdateManager {
    private static final String ROOT="https://api.github.com/repos/YuriPHB/phb-dmr/releases";
    private static final String APK_PREFIX="/YuriPHB/phb-dmr/releases/download/";
    private static final int MAX_APK=16*1024*1024;
    private static boolean busy;
    private static final String SESSION_PREF="dmr-update-session";
    static boolean installBlocked(Context c){
        android.content.SharedPreferences p=c.getSharedPreferences(SESSION_PREF,Context.MODE_PRIVATE);
        int id=p.getInt("id",-1);if(id<0)return false;
        try{if(c.getPackageManager().getPackageInstaller().getSessionInfo(id)!=null)return true;}
        catch(RuntimeException e){return true;}
        p.edit().remove("id").apply();return false;
    }
    static void clearInstall(Context c){c.getSharedPreferences(SESSION_PREF,Context.MODE_PRIVATE).edit().remove("id").apply();}
    static void cancelInstall(Context c){
        int id=c.getSharedPreferences(SESSION_PREF,Context.MODE_PRIVATE).getInt("id",-1);
        if(id<0)return;
        try{c.getPackageManager().getPackageInstaller().abandonSession(id);}
        catch(RuntimeException e){if(installBlocked(c)){toast(c,"Não foi possível cancelar; confira o instalador Android.");return;}}
        clearInstall(c);toast(c,"Instalação cancelada.");
    }
    private static final class Candidate{
        final String version,notes,apk,manifest,sig;
        Candidate(String version,String notes,String apk,String manifest,String sig){this.version=version;this.notes=notes;this.apk=apk;this.manifest=manifest;this.sig=sig;}
    }
    static void show(MainActivity activity){
        if(busy){toast(activity,"Consulta em andamento");return;}
        if(installBlocked(activity)){new AlertDialog.Builder(activity).setTitle("Instalação pendente")
            .setMessage("Finalize ou cancele a instalação no Android antes de usar BM/LAN.")
            .setPositiveButton("Cancelar instalação",(d,w)->cancelInstall(activity)).setNegativeButton("Fechar",null).show();return;}
        new AlertDialog.Builder(activity).setTitle("Atualizações GitHub")
            .setItems(new String[]{"Consultar canal LAB","Consultar canal estável","Abrir releases no navegador"},(d,w)->{
                if(w==2){try{activity.startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse("https://github.com/YuriPHB/phb-dmr/releases")));}catch(RuntimeException e){toast(activity,"Navegador indisponível");}}
                else check(activity,w==0);
            }).setNegativeButton("Fechar",null).show();
    }
    private static void check(MainActivity activity,boolean lab){
        if(busy||!activity.updateIdle()){toast(activity,"Desconecte BM/LAN antes da consulta");return;}busy=true;
        new Thread(()->{
            Candidate candidate=null;String error="";
            try{
                JSONArray releases=new JSONArray(new String(fetch(ROOT+"?per_page=20",512*1024),StandardCharsets.UTF_8));
                for(int i=0;i<releases.length();i++){
                    JSONObject r=releases.getJSONObject(i);if(r.optBoolean("draft")||r.optBoolean("prerelease")!=lab)continue;
                    JSONArray assets=r.optJSONArray("assets");if(assets==null)continue;
                    String apk="",manifest="",sig="";
                    for(int a=0;a<assets.length();a++){
                        JSONObject asset=assets.getJSONObject(a);String name=asset.optString("name"),url=asset.optString("browser_download_url");
                        if(!releaseAsset(url))continue;
                        if(name.equals("PHB-DMR.apk"))apk=url;
                        if(name.equals("dmr-update.json"))manifest=url;
                        if(name.equals("dmr-update.sig"))sig=url;
                    }
                    if(!apk.isEmpty()&&!manifest.isEmpty()&&!sig.isEmpty()){candidate=new Candidate(r.optString("tag_name"),r.optString("body"),apk,manifest,sig);break;}
                }
                if(candidate==null)error="Nenhuma release com APK e manifesto assinado publicado neste canal.";
            }catch(Exception e){error="Consulta indisponível: TLS/rede ou resposta inválida. Use o BAT se necessário.";}
            Candidate c=candidate;String msg=error;
            activity.runOnUiThread(()->{busy=false;if(activity.isFinishing()||activity.isDestroyed())return;if(c==null){new AlertDialog.Builder(activity).setTitle("Atualizações").setMessage(msg).setPositiveButton("OK",null).show();return;}
                boolean debug=(activity.getApplicationInfo().flags&ApplicationInfo.FLAG_DEBUGGABLE)!=0;
                AlertDialog.Builder d=new AlertDialog.Builder(activity).setTitle("Release "+c.version)
                    .setMessage((c.notes.length()>800?c.notes.substring(0,800):c.notes)+(debug?"\nInstalação desativada na build debug; requer chave permanente.":"\nAssinatura será verificada antes da instalação."))
                    .setNegativeButton("Fechar",null);
                if(!debug)d.setPositiveButton("Verificar e baixar",(x,y)->download(activity,c,lab));d.show();
            });
        },"DMR-update-check").start();
    }
    static boolean releaseAsset(String value){
        try{URL url=new URL(value);return "https".equals(url.getProtocol())&&"github.com".equalsIgnoreCase(url.getHost())&&url.getPort()==-1&&url.getUserInfo()==null&&url.getPath().startsWith(APK_PREFIX)&&url.getQuery()==null&&url.getRef()==null;}
        catch(Exception e){return false;}
    }
    private static HttpsURLConnection connect(String value)throws Exception{
        // No arbitrary host or HTTP redirects; GitHub API and official release asset CDN only.
        URL url=new URL(value);
        for(int i=0;i<5;i++){
            String host=url.getHost().toLowerCase(Locale.ROOT);
            if(!"https".equals(url.getProtocol())||url.getUserInfo()!=null||(url.getPort()!=-1&&url.getPort()!=443)
                ||!(host.equals("api.github.com")||host.equals("github.com")||host.equals("release-assets.githubusercontent.com")||host.equals("objects.githubusercontent.com")))throw new IOException("host");
            HttpsURLConnection c=(HttpsURLConnection)url.openConnection();c.setSSLSocketFactory(BmTls.systemFactory());c.setInstanceFollowRedirects(false);c.setConnectTimeout(10000);c.setReadTimeout(10000);c.setRequestProperty("User-Agent","PHB-DMR");
            int status=c.getResponseCode();
            if(status>=300&&status<400){String location=c.getHeaderField("Location");c.disconnect();if(location==null)throw new IOException();url=new URL(url,location);continue;}
            if(status!=200){c.disconnect();throw new IOException("HTTP");}return c;
        }throw new IOException("redirect");
    }
    private static byte[] fetch(String url,int limit)throws Exception{
        HttpsURLConnection c=connect(url);try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1){if(out.size()+n>limit)throw new IOException("limit");out.write(b,0,n);}return out.toByteArray();
        }finally{c.disconnect();}
    }
    private static String hex(byte[] bytes){StringBuilder h=new StringBuilder();for(byte b:bytes)h.append(String.format(Locale.ROOT,"%02x",b&255));return h.toString();}
    private static android.content.pm.Signature installed(MainActivity a)throws Exception{
        PackageInfo p=a.getPackageManager().getPackageInfo(a.getPackageName(),PackageManager.GET_SIGNATURES);
        if(p.signatures==null||p.signatures.length!=1)throw new SecurityException("certificado");return p.signatures[0];
    }
    static boolean signatureValid(byte[] manifest,byte[] signature,PublicKey key)throws GeneralSecurityException{
        java.security.Signature verifier=java.security.Signature.getInstance("SHA256withRSA");verifier.initVerify(key);verifier.update(manifest);return verifier.verify(signature);
    }
    private static void download(MainActivity a,Candidate c,boolean lab){
        if(busy||!a.updateIdle()||(a.getApplicationInfo().flags&ApplicationInfo.FLAG_DEBUGGABLE)!=0)return;busy=true;
        new Thread(()->{
            File file=null;boolean accepted=false;String message="Não foi possível verificar o update.";
            try{
                android.content.pm.Signature cert=installed(a);
                PublicKey key=CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(cert.toByteArray())).getPublicKey();
                byte[] manifest=fetch(c.manifest,16384),sig=fetch(c.sig,4096);
                if(!signatureValid(manifest,sig,key))throw new SecurityException("manifesto");
                JSONObject m=new JSONObject(new String(manifest,StandardCharsets.UTF_8));int version=m.getInt("versionCode"),size=m.getInt("size");
                int current=a.getPackageManager().getPackageInfo(a.getPackageName(),0).versionCode;
                if(m.getInt("schema")!=1||!m.getString("package").equals(a.getPackageName())||version<=current||m.getInt("minSdk")>Build.VERSION.SDK_INT
                    ||size<1||size>MAX_APK||!m.getString("sha256").matches("[a-f0-9]{64}")||!m.getString("channel").equals(lab?"lab":"stable"))throw new SecurityException("metadados");
                file=File.createTempFile("dmr-update-",".apk",a.getCacheDir());MessageDigest md=MessageDigest.getInstance("SHA-256");int count=0;
                HttpsURLConnection conn=connect(c.apk);
                try(InputStream in=conn.getInputStream();FileOutputStream out=new FileOutputStream(file)){
                    byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){count+=n;if(count>size)throw new IOException("size");md.update(b,0,n);out.write(b,0,n);}
                }finally{conn.disconnect();}
                if(count!=size||!hex(md.digest()).equals(m.getString("sha256")))throw new SecurityException("SHA256");
                PackageInfo apk=a.getPackageManager().getPackageArchiveInfo(file.getAbsolutePath(),PackageManager.GET_SIGNATURES);
                if(apk==null||!a.getPackageName().equals(apk.packageName)||apk.versionCode!=version||apk.signatures==null||apk.signatures.length!=1||!cert.equals(apk.signatures[0]))throw new SecurityException("APK");
                boolean abi=false;try(ZipFile zip=new ZipFile(file)){for(String arch:Build.SUPPORTED_ABIS){java.util.Enumeration<? extends java.util.zip.ZipEntry> entries=zip.entries();while(entries.hasMoreElements()){String name=entries.nextElement().getName();if(name.startsWith("lib/"+arch+"/")&&name.endsWith(".so")){abi=true;break;}}if(abi)break;}}
                if(!abi)throw new SecurityException("ABI");
                accepted=true;message="APK validado, versionCode "+version+". O Android pedirá confirmação.";
            }catch(Exception|LinkageError e){message="Atualização rejeitada: assinatura, versão, arquivo ou rede inválida. Nenhum app foi removido.";}
            File ready=file;boolean ok=accepted;String report=message;
            a.runOnUiThread(()->{busy=false;if(a.isFinishing()||a.isDestroyed()||!ok){if(ready!=null)ready.delete();if(!a.isFinishing())toast(a,report);return;}
                new AlertDialog.Builder(a).setTitle("Instalar atualização?").setMessage(report)
                    .setNegativeButton("Cancelar",(d,w)->ready.delete()).setOnCancelListener(d->ready.delete())
                    .setPositiveButton("Instalar",(d,w)->install(a,ready)).show();});
        },"DMR-update-download").start();
    }
    private static void install(MainActivity a,File file){
        if(busy||!a.updateIdle()){file.delete();toast(a,"Desconecte antes de instalar");return;}busy=true;
        new Thread(()->{
            PackageInstaller pi=a.getPackageManager().getPackageInstaller();int id=-1;
            try{
                PackageInstaller.SessionParams params=new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
                params.setAppPackageName(a.getPackageName());params.setSize(file.length());id=pi.createSession(params);
                try(PackageInstaller.Session session=pi.openSession(id);InputStream in=new FileInputStream(file);OutputStream out=session.openWrite("base.apk",0,file.length())){
                    byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)out.write(b,0,n);session.fsync(out);
                }
                // Recheck the user is still idle on the UI thread before committing session.
                final int sid=id;a.runOnUiThread(()->{
                    busy=false;
                    if(a.isFinishing()||!a.updateIdle()){try{pi.abandonSession(sid);}catch(Exception ignored){}toast(a,"Instalação cancelada; rádio em uso");return;}
                    try(PackageInstaller.Session session=pi.openSession(sid)){
                        Intent callback=new Intent(a,UpdateInstallReceiver.class);
                        int flags=PendingIntent.FLAG_UPDATE_CURRENT|(Build.VERSION.SDK_INT>=31?PendingIntent.FLAG_MUTABLE:0);
                        if(!a.getSharedPreferences(SESSION_PREF,Context.MODE_PRIVATE).edit().putInt("id",sid).commit())throw new IOException("session");
                        session.commit(PendingIntent.getBroadcast(a,sid,callback,flags).getIntentSender());
                    }catch(Exception e){try{pi.abandonSession(sid);}catch(Exception ignored){}clearInstall(a);toast(a,"Instalação indisponível");}
                });
            }catch(Exception e){if(id>=0)try{pi.abandonSession(id);}catch(Exception ignored){}a.runOnUiThread(()->{busy=false;toast(a,"Falha ao preparar instalação");});}
            finally{file.delete();}
        },"DMR-update-install").start();
    }
    private static void toast(Context context,String text){Toast.makeText(context,text,Toast.LENGTH_LONG).show();}
}
