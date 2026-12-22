// SPDX-License-Identifier: GPL-3.0-only
package br.com.yuriphb.dmr;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import br.com.yuriphb.dmr.core.BmTls;
import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import javax.net.ssl.*;
import org.json.*;

/** Bounded public identity cache; no credentials, bulk downloads or external history. */
final class RadioIdDirectory implements AutoCloseable {
    static final class Identity {
        final String call,name;
        Identity(String call,String name){this.call=cleanCall(call);this.name=cleanName(name);}
        boolean empty(){return call.isEmpty()&&name.isEmpty();}
    }
    private static final Identity EMPTY=new Identity("","");
    interface Result {void accept(Identity identity);}
    private final Context context;
    private final SharedPreferences prefs;
    private final ThreadPoolExecutor worker=new ThreadPoolExecutor(1,1,0,TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(8),r->new Thread(r,"DMR-RadioID"),new ThreadPoolExecutor.AbortPolicy());
    private final Map<Integer,CacheEntry> cache=new LinkedHashMap<Integer,CacheEntry>(128,0.75f,true){
        @Override protected boolean removeEldestEntry(Map.Entry<Integer,CacheEntry> e){return size()>128;}
    };
    private final Map<Integer,List<Result>> pending=new HashMap<>();
    private boolean closed;
    private static final class CacheEntry {
        final Identity identity;final long until;
        CacheEntry(Identity identity,long until){this.identity=identity;this.until=until;}
        boolean valid(long now){return until>now&&until-now<=86400000L;}
    }
    RadioIdDirectory(Context c){
        context=c.getApplicationContext();
        prefs=context.getSharedPreferences("radioid-cache",Context.MODE_PRIVATE);
        try{
            JSONArray rows=new JSONArray(prefs.getString("entries","[]"));
            long now=System.currentTimeMillis();
            for(int i=0;i<Math.min(rows.length(),128);i++){
                JSONObject row=rows.optJSONObject(i);if(row==null)continue;
                int id=row.optInt("id",0);
                CacheEntry e=new CacheEntry(new Identity(row.optString("call",""),row.optString("name","")),row.optLong("until",0));
                if(validId(id)&&e.valid(now))cache.put(id,e);
            }
        }catch(JSONException ignored){}
    }
    private static boolean validId(int id){return id>=1000000&&id<=9999999;}
    private void persist(){
        JSONArray rows=new JSONArray();long now=System.currentTimeMillis();
        for(Map.Entry<Integer,CacheEntry> row:cache.entrySet()){
            CacheEntry e=row.getValue();if(!e.valid(now))continue;
            try{rows.put(new JSONObject().put("id",row.getKey()).put("call",e.identity.call).put("name",e.identity.name).put("until",e.until));}
            catch(JSONException ignored){}
        }
        prefs.edit().putString("entries",rows.toString()).apply();
    }
    synchronized void resolve(int id,Result result){
        if(closed||!validId(id))return;
        CacheEntry entry=cache.get(id);
        if(entry!=null&&entry.valid(System.currentTimeMillis())){result.accept(entry.identity);return;}
        List<Result> waiting=pending.get(id);
        if(waiting!=null){if(waiting.size()<8)waiting.add(result);return;}
        waiting=new ArrayList<>();waiting.add(result);pending.put(id,waiting);
        try{worker.execute(()->{
            Identity identity=EMPTY;
            try{
                try{identity=request(id,BmTls.systemFactory());}
                catch(IOException error){
                    if(!BmTls.canRetryWithRoots(error,Build.VERSION.SDK_INT))throw error;
                    try(InputStream x1=context.getResources().openRawResource(R.raw.isrg_root_x1);
                        InputStream x2=context.getResources().openRawResource(R.raw.isrg_root_x2)){
                        identity=request(id,BmTls.isrgFactory(x1,x2));
                    }
                }
            }catch(Exception ignored){} // numeric ID remains visible
            List<Result> callbacks;
            synchronized(RadioIdDirectory.this){
                callbacks=pending.remove(id);
                if(closed)return;
                cache.put(id,new CacheEntry(identity,System.currentTimeMillis()+(identity.empty()?60000L:86400000L)));
                persist();
            }
            if(callbacks!=null)for(Result callback:callbacks)callback.accept(identity);
        });}catch(RejectedExecutionException busy){pending.remove(id);}
    }
    private static Identity request(int id,SSLSocketFactory tls)throws Exception{
        HttpsURLConnection c=(HttpsURLConnection)new URL("https://database.radioid.net/api/dmr/user/?id="+id).openConnection();
        try{
            c.setSSLSocketFactory(tls);c.setConnectTimeout(5000);c.setReadTimeout(5000);
            c.setInstanceFollowRedirects(false);c.setRequestProperty("Accept","application/json");
            c.setRequestProperty("User-Agent","PHB-DMR (https://github.com/YuriPHB/phb-dmr)");
            if(c.getResponseCode()!=200)return EMPTY;
            ByteArrayOutputStream data=new ByteArrayOutputStream();
            try(InputStream in=c.getInputStream()){
                byte[] buf=new byte[2048];int read;
                while((read=in.read(buf))!=-1){if(data.size()+read>32768)return EMPTY;data.write(buf,0,read);}
            }
            return parseIdentity(id,new String(data.toByteArray(),StandardCharsets.UTF_8));
        }finally{c.disconnect();}
    }
    private static String cleanCall(String raw){
        String call=raw.trim().toUpperCase(Locale.ROOT);return call.matches("[A-Z0-9/]{3,12}")?call:"";
    }
    private static String cleanName(String raw){
        String name=raw.replaceAll("[\\p{Cntrl}\\p{Cf}]"," ").replaceAll("\\s+"," ").trim();
        if(name.equalsIgnoreCase("null"))return "";
        return name.length()>64?name.substring(0,64):name;
    }
    private static String field(JSONObject user,String key){return user.isNull(key)?"":user.optString(key,"");}
    static Identity parseIdentity(int id,String json)throws JSONException{
        JSONArray users=new JSONObject(json).optJSONArray("results");
        if(users==null)return EMPTY;
        for(int i=0;i<users.length();i++){
            JSONObject user=users.optJSONObject(i);
            if(user==null||user.optInt("id",-1)!=id)continue;
            String name=(field(user,"fname")+" "+field(user,"surname")).trim();
            if(name.isEmpty())name=field(user,"name");
            Identity identity=new Identity(field(user,"callsign"),name);
            if(!identity.empty())return identity;
        }
        return EMPTY;
    }
    static String parse(int id,String json)throws JSONException{return parseIdentity(id,json).call;}
    @Override public synchronized void close(){closed=true;worker.shutdownNow();pending.clear();cache.clear();}
}
