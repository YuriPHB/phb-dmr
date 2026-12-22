// SPDX-License-Identifier: GPL-3.0-only
package br.com.yuriphb.dmr.core;

/** Main-thread arbiter: a held OEM key never re-arms after timeout or a refused press. */
public final class PttControl {
    public enum Source { NONE, SCREEN, NATIVE }
    private Source owner=Source.NONE;
    private boolean nativeHeld;
    public Source owner(){return owner;}
    public boolean press(Source source,boolean ready){
        if(source==Source.NONE)return false;
        if(source==Source.NATIVE){
            if(nativeHeld)return false;
            nativeHeld=true;
        }
        if(!ready||owner!=Source.NONE)return false;
        owner=source;return true;
    }
    public boolean release(Source source){
        if(source==Source.NATIVE)nativeHeld=false;
        if(source==Source.NONE||owner!=source)return false;
        owner=Source.NONE;return true;
    }
    /** Stop on fault, disconnect or timeout; require physical UP before another OEM TX. */
    public void cancel(){owner=Source.NONE;}
}
