// SPDX-License-Identifier: GPL-3.0-only
package br.com.yuriphb.dmr;
import android.media.*;
import java.util.Arrays;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;

/** Bounded RX queue; generation tags prevent a stale call bleeding into the next one. */
final class BmAudio implements AutoCloseable {
    interface Error {void onError(String message);}
    private static final class Frame {
        final int generation;final byte[] data;
        Frame(int generation,byte[] data){this.generation=generation;this.data=data.clone();}
    }
    private final ArrayBlockingQueue<Frame> queue=new ArrayBlockingQueue<>(8);
    private final Error error;
    private volatile boolean closed;
    private volatile int generation;
    private volatile int level=-60;private volatile boolean meter;
    private volatile int percent;
    int level(){return level;}
    int percent(){return percent;}
    void meter(boolean value){meter=value;if(!value){level=-60;percent=0;}}
    private final Thread worker;
    BmAudio(Error e){error=e;worker=new Thread(this::play,"BM-voz-RX");worker.start();}
    synchronized void offer(byte[] b){
        if(closed||b.length!=27)return;
        Frame frame=new Frame(generation,b);
        if(!queue.offer(frame)){queue.poll();queue.offer(frame);}
    }
    synchronized void reset(){generation++;queue.clear();level=-60;percent=0;}
    private void play(){
        AudioTrack track=null;NativeVocoder decoder=null;
        int current=-1,rate=0,frames=0;
        short[] expanded=new short[320];
        try{
            while(!closed){
                Frame frame=queue.poll(200,TimeUnit.MILLISECONDS);
                int next=generation;
                if(current!=next){
                    if(track!=null){track.pause();track.flush();track.play();}
                    if(decoder!=null){decoder.close();decoder=null;}
                    current=next;
                }
                if(frame==null||frame.generation!=current||current!=generation)continue;
                if(decoder==null)decoder=new NativeVocoder();
                if(track==null){
                    // 8 kHz on the radio, or 16 kHz on devices that reject direct 8 kHz output.
                    for(int candidate:new int[]{8000,16000}){
                        try{
                            int min=AudioTrack.getMinBufferSize(candidate,AudioFormat.CHANNEL_OUT_MONO,AudioFormat.ENCODING_PCM_16BIT);
                            if(min<=0)continue;
                            track=new AudioTrack(AudioManager.STREAM_MUSIC,candidate,AudioFormat.CHANNEL_OUT_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(min,candidate*240/1000),AudioTrack.MODE_STREAM);
                            if(track.getState()==AudioTrack.STATE_INITIALIZED){track.play();rate=candidate;break;}
                        }catch(RuntimeException ignored){}
                        if(track!=null){track.release();track=null;}
                    }
                    if(track==null)throw new IllegalStateException("saída 8/16kHz");
                }
                for(int off=0;off<27&&!closed&&current==generation;off+=9){
                    short[] pcm=decoder.decode(Arrays.copyOfRange(frame.data,off,off+9));
                    if(meter&&++frames%3==0){long sum=0;for(short x:pcm)sum+=(long)x*x;level=br.com.yuriphb.dmr.core.AudioLevel.dbfs(sum,pcm.length);int now=(int)Math.min(100,Math.sqrt((double)sum/Math.max(1,pcm.length))/327.68);percent=Math.max(now,(int)(percent*0.65));}
                    if(rate==16000){
                        for(int i=0;i<pcm.length;i++){expanded[2*i]=pcm[i];expanded[2*i+1]=(short)(((int)pcm[i]+pcm[Math.min(i+1,pcm.length-1)])/2);}
                        pcm=expanded;
                    }
                    for(int n=0;n<pcm.length&&!closed&&current==generation;){
                        int written=track.write(pcm,n,pcm.length-n);
                        if(written<=0)throw new IllegalStateException("AudioTrack");n+=written;
                    }
                }
            }
        }catch(InterruptedException ignored){}catch(RuntimeException|LinkageError e){if(!closed)error.onError("RX: áudio indisponível ("+e.getClass().getSimpleName()+")");}
        finally{if(track!=null){try{track.stop();}catch(RuntimeException ignored){}track.release();}if(decoder!=null)decoder.close();}
    }
    public void close(){closed=true;reset();worker.interrupt();}
}
