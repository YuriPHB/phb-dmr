// SPDX-License-Identifier: GPL-3.0-only
package br.com.yuriphb.dmr;

/** 8 kHz, mono, 160 signed PCM samples <-> 9 bytes of DMR AMBE+2. */
final class NativeVocoder implements AutoCloseable {
    static final boolean AVAILABLE;
    static {boolean ok=false;try{System.loadLibrary("yurivocoder");ok=true;}catch(LinkageError|SecurityException ignored){}AVAILABLE=ok;}
    private long handle;
    NativeVocoder(){if(!AVAILABLE||(handle=create())==0)throw new IllegalStateException("Codec AMBE indisponível");}
    synchronized byte[] encode(short[] pcm){
        if(handle==0||pcm.length!=160)throw new IllegalStateException("PCM");
        byte[] out=new byte[9];encodeFrame(handle,pcm,out);return out;
    }
    synchronized short[] decode(byte[] bits){
        if(handle==0||bits.length!=9)throw new IllegalStateException("AMBE");
        short[] out=new short[160];decodeFrame(handle,bits,out);return out;
    }
    public synchronized void close(){if(handle!=0){destroy(handle);handle=0;}}
    private static native long create();
    private static native void destroy(long h);
    private static native void encodeFrame(long h,short[] pcm,byte[] ambe);
    private static native void decodeFrame(long h,byte[] ambe,short[] pcm);
}
