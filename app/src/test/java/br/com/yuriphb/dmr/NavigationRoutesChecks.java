// SPDX-License-Identifier: GPL-3.0-only
package br.com.yuriphb.dmr;

import static br.com.yuriphb.dmr.NavigationRoutes.*;

/** Also runnable on a plain JVM, without the Android SDK. */
public final class NavigationRoutesChecks {
    private static int checks;
    private static void equal(Object expected,Object actual){
        if(!expected.equals(actual))throw new AssertionError("expected "+expected+", actual "+actual);
        checks++;
    }
    public static int run(){
        checks=0;
        NavigationRoutes r=new NavigationRoutes();
        int[] parents={-1,PTT,PTT,PTT,AJUST,RADIO,RADIO,RADIO,RADIO,LAN};
        int[] tabs={PTT,RADIO,APPS,AJUST,AJUST,RADIO,RADIO,RADIO,RADIO,RADIO};
        for(int p=PTT;p<=DISCOVER;p++){equal(parents[p],r.parent(p));equal(tabs[p],r.tab(p));}
        for(int p:new int[]{PTT,RADIO,AJUST}){
            String tag=p==PTT?"ptt-details":p==RADIO?"radio-diag":"diag";
            r.enter(p,DIAG);equal(p,r.parent(DIAG));equal(p,r.tab(DIAG));equal(tag,r.returnTag(DIAG));
            r.enter(DIAG,TG);equal(DIAG,r.parent(TG));equal(p,r.tab(TG));equal("diag-api",r.returnTag(TG));
            // Returning is a pop, not a new entry; origin remains intact.
            equal(p,r.parent(DIAG));equal(tag,r.returnTag(DIAG));
            NavigationRoutes restored=new NavigationRoutes();restored.restore(r.diagOrigin(),r.tgOrigin());
            equal(p,restored.tab(TG));equal(DIAG,restored.parent(TG));equal(p,restored.parent(DIAG));
        }
        r.enter(RADIO,TG);equal(RADIO,r.parent(TG));equal("talkgroups",r.returnTag(TG));equal(RADIO,r.tab(TG));
        equal("dmr",r.returnTag(DMR));equal("lan",r.returnTag(LAN));equal("lan-scan",r.returnTag(DISCOVER));
        r.restore(-77,88);equal(AJUST,r.parent(DIAG));equal(RADIO,r.parent(TG));equal(PTT,r.tab(88));
        return checks;
    }
    public static void main(String[] args){System.out.println("Navigation route checks: "+run()+" PASSED");}
}
