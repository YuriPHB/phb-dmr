// SPDX-License-Identifier: GPL-3.0-only
package br.com.yuriphb.dmr;
import android.content.*;
import org.json.*;
import java.text.SimpleDateFormat;
import java.util.*;

/** Bounded metadata only. Uses LAB15 preference key for backward-compatible migration. */
final class ReceiveHistory {
    private final SharedPreferences prefs,profile;
    ReceiveHistory(Context c){prefs=c.getSharedPreferences("dmr-rx-history",Context.MODE_PRIVATE);profile=c.getSharedPreferences("profile",Context.MODE_PRIVATE);}
    private JSONArray read(){try{return new JSONArray(prefs.getString("rows","[]"));}catch(JSONException e){return new JSONArray();}}
    int limit(){return Math.max(20,Math.min(200,profile.getInt("historyLimit",100)));}
    private void write(JSONArray rows){prefs.edit().putString("rows",rows.toString()).apply();}
    String add(long time,int source,int dest,boolean group,String call,String name){return add(time,source,dest,group,call,name,false);}
    String add(long time,int source,int dest,boolean group,String call,String name,boolean tx){
        String token=UUID.randomUUID().toString();JSONArray old=read(),rows=new JSONArray();
        try{rows.put(new JSONObject().put("token",token).put("time",time).put("source",source).put("dest",dest).put("group",group)
            .put("call",call).put("name",name).put("tx",tx).put("duration",0));}catch(JSONException e){return "";}
        for(int i=0;i<Math.min(limit()-1,old.length());i++)if(old.optJSONObject(i)!=null)rows.put(old.optJSONObject(i));
        write(rows);return token;
    }
    private interface Edit{void apply(JSONObject row)throws JSONException;}
    private void edit(String token,Edit edit){
        if(token==null||token.isEmpty())return;JSONArray rows=read();
        for(int i=0;i<rows.length();i++){JSONObject row=rows.optJSONObject(i);if(row==null||!token.equals(row.optString("token")))continue;
            try{edit.apply(row);write(rows);}catch(JSONException ignored){}return;}
    }
    void enrich(String token,String call,String name){edit(token,r->{if(!call.isEmpty())r.put("call",call);if(!name.isEmpty())r.put("name",name);});}
    void identify(String token,int source,int dest,boolean group,String call){edit(token,r->{r.put("source",source).put("dest",dest).put("group",group);if(!call.isEmpty())r.put("call",call);});}
    void finish(String token,long millis){edit(token,r->r.put("duration",Math.max(0,millis/1000)));}
    void clear(){prefs.edit().remove("rows").apply();}
    JSONObject[] rows(){
        JSONArray all=read();ArrayList<JSONObject> out=new ArrayList<>();
        for(int i=0;i<Math.min(all.length(),limit());i++)if(all.optJSONObject(i)!=null)out.add(all.optJSONObject(i));
        return out.toArray(new JSONObject[0]);
    }
    static String line(JSONObject r){
        String call=r.optString("call"),name=r.optString("name");int src=r.optInt("source");
        return new SimpleDateFormat("dd/MM HH:mm:ss",Locale.ROOT).format(new Date(r.optLong("time")))+" • "+(r.optBoolean("tx")?"TX ":"RX ")+
            (src>0?Integer.toString(src):"sem ID")+(call.isEmpty()?"":" "+call)+(name.isEmpty()?"":"\n"+name)+"\n"+
            (r.optBoolean("group")?"TG ":"ID ")+r.optInt("dest")+" • "+r.optLong("duration")+"s";
    }
    String[] lines(){JSONObject[] rows=rows();String[] lines=new String[rows.length];for(int i=0;i<rows.length;i++)lines[i]=line(rows[i]);return lines;}
    private static String csvField(String text){
        String s=text.replace("\r"," ").replace("\n"," ");
        // Prevent spreadsheet formula injection from external names.
        if(s.matches("^[=+@-].*"))s="'"+s;
        return "\""+s.replace("\"","\"\"")+"\"";
    }
    String csv(){
        StringBuilder b=new StringBuilder("hora_local,direcao,id_origem,indicativo,nome,destino,grupo,duracao_s\n");
        SimpleDateFormat fmt=new SimpleDateFormat("yyyy-MM-dd HH:mm:ss",Locale.ROOT);
        for(JSONObject r:rows())b.append(csvField(fmt.format(new Date(r.optLong("time"))))).append(',').append(r.optBoolean("tx")?"TX":"RX").append(',')
            .append(r.optInt("source")).append(',').append(csvField(r.optString("call"))).append(',').append(csvField(r.optString("name"))).append(',')
            .append(r.optInt("dest")).append(',').append(r.optBoolean("group")).append(',').append(r.optLong("duration")).append('\n');
        return b.toString();
    }
}
