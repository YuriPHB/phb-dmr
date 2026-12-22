// SPDX-License-Identifier: GPL-3.0-only
package br.com.yuriphb.dmr.core;
/** RMS level relative to full-scale PCM, not RF power. */
public final class AudioLevel{
    private AudioLevel(){}
    public static int dbfs(long sumSquares,int n){
        if(n<=0||sumSquares<=0)return -60;
        return Math.max(-60,Math.min(0,(int)Math.round(10.0*Math.log10(sumSquares/(n*1073741824.0)))));
    }
}
