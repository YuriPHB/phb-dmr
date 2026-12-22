// SPDX-License-Identifier: GPL-3.0-only
package br.com.yuriphb.dmr;

/** Navigation only; no Android dependencies, no PTT or network actions. */
final class NavigationRoutes {
    static final int PTT=0,RADIO=1,APPS=2,AJUST=3,DIAG=4,DMR=5,LAN=6,TG=7,IMPORT=8,DISCOVER=9;
    private int diagOrigin=AJUST,tgOrigin=RADIO;
    void enter(int from,int to){
        if(from==to)return;
        if(to==DIAG)diagOrigin=validDiag(from)?from:AJUST;
        if(to==TG)tgOrigin=from==DIAG?DIAG:RADIO;
    }
    private static boolean validDiag(int p){return p==PTT||p==RADIO||p==AJUST;}
    int diagOrigin(){return diagOrigin;}
    int tgOrigin(){return tgOrigin;}
    void restore(int diag,int tg){diagOrigin=validDiag(diag)?diag:AJUST;tgOrigin=tg==DIAG?DIAG:RADIO;}
    int tab(int page){
        if(page==DIAG)return diagOrigin;
        if(page==TG)return tgOrigin==DIAG?diagOrigin:RADIO;
        if(page==DMR||page==LAN||page==IMPORT||page==DISCOVER)return RADIO;
        return page>=PTT&&page<=AJUST?page:PTT;
    }
    int parent(int page){
        switch(page){
            case DIAG:return diagOrigin;
            case TG:return tgOrigin;
            case DMR:case LAN:case IMPORT:return RADIO;
            case DISCOVER:return LAN;
            case RADIO:case APPS:case AJUST:return PTT;
            default:return -1;
        }
    }
    String returnTag(int page){
        switch(page){
            case DIAG:return diagOrigin==PTT?"ptt-details":diagOrigin==RADIO?"radio-diag":"diag";
            case TG:return tgOrigin==DIAG?"diag-api":"talkgroups";
            case DMR:return "dmr";
            case LAN:return "lan";
            case DISCOVER:return "lan-scan";
            case IMPORT:return "dmr";
            default:return "ptt";
        }
    }
}
