// SPDX-License-Identifier: GPL-3.0-only
package br.com.yuriphb.dmr;

import android.media.*;

/** A single service-owned PTT capture, independent of Activity and screen state. */
final class BmMicrophone implements AutoCloseable {
    interface Sink {
        boolean burst(byte[] ambe);
        void meter(int percent);
        default boolean meterEnabled(){return true;}
        default void dbfs(int value){}
        void ended(String result);
    }
    private final Sink sink;
    private final Thread thread;
    private volatile boolean closed;
    private AudioRecord record;
    BmMicrophone(Sink sink){this.sink=sink;thread=new Thread(this::capture,"DMR-mic");}
    void start(){thread.start();}
    boolean busy(){return thread.isAlive();}
    @Override public synchronized void close(){
        closed=true;
        if(record!=null)try{record.stop();}catch(RuntimeException ignored){}
    }
    private void capture(){
        AudioRecord rec=null;NativeVocoder codec=null;
        String reason="captura encerrada";
        try{
            int rate=0;
            for(int candidate:new int[]{8000,16000}){
                if(closed)return;
                try{
                    int min=AudioRecord.getMinBufferSize(candidate,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
                    if(min<=0)continue;
                    rec=new AudioRecord(MediaRecorder.AudioSource.MIC,candidate,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(min,1920));
                    if(rec.getState()==AudioRecord.STATE_INITIALIZED){rate=candidate;break;}
                    rec.release();rec=null;
                }catch(RuntimeException e){if(rec!=null)try{rec.release();}catch(RuntimeException ignored){}rec=null;}
            }
            if(rec==null)throw new IllegalStateException("AudioRecord");
            codec=new NativeVocoder();
            synchronized(this){
                if(closed)return;
                record=rec;rec.startRecording();
                if(rec.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw new IllegalStateException("mic");
            }
            short[] input=new short[rate/50],pcm=new short[160];
            byte[] burst=new byte[27];int pcmPos=0,ambePos=0,iteration=0;
            boolean carry=false;short sample=0;
            while(!closed){
                int n=rec.read(input,0,input.length);
                if(n<=0){reason="leitura mic interrompida";break;}
                boolean measure=sink.meterEnabled();long sum=0;
                for(int i=0;i<n&&!closed;i++){
                    short value=input[i];if(measure)sum+=(long)value*value;
                    if(rate==16000){
                        if(!carry){sample=value;carry=true;continue;}
                        value=(short)(((int)sample+value)/2);carry=false;
                    }
                    pcm[pcmPos++]=value;
                    if(pcmPos==160){
                        pcmPos=0;byte[] bits=codec.encode(pcm);System.arraycopy(bits,0,burst,ambePos,9);ambePos+=9;
                        if(ambePos==27){
                            if(closed||!sink.burst(burst)){reason="canal TX encerrado";return;}
                            ambePos=0;
                        }
                    }
                }
                if(measure&&++iteration%3==0){sink.meter((int)Math.min(100,Math.sqrt((double)sum/n)/327.68));sink.dbfs(br.com.yuriphb.dmr.core.AudioLevel.dbfs(sum,n));}
            }
        }catch(RuntimeException|LinkageError e){reason="mic/codec indisponível ("+e.getClass().getSimpleName()+")";}
        finally{
            synchronized(this){if(record==rec)record=null;}
            if(rec!=null){try{rec.stop();}catch(RuntimeException ignored){}try{rec.release();}catch(RuntimeException ignored){}}
            if(codec!=null)codec.close();
            if(!closed)sink.ended(reason);
        }
    }
}
