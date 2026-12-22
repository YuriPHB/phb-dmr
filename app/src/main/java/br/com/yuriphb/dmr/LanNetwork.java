// SPDX-License-Identifier: GPL-3.0-only
package br.com.yuriphb.dmr;

import android.net.DhcpInfo;
import android.net.wifi.WifiManager;
import br.com.yuriphb.dmr.core.LanFrame;
import br.com.yuriphb.dmr.core.LanDiscoveryFrame;
import java.net.*;
import java.util.*;

/** Finds a Wi-Fi client or hotspot interface without requiring active internet. */
final class LanNetwork {
    final String ip, gateway, name;
    final int prefix;
    private LanNetwork(String ip,int prefix,String gateway,String name){
        this.ip=ip;this.prefix=prefix;this.gateway=gateway;this.name=name;
    }
    static boolean wifiInterface(String name){
        String n=name.toLowerCase(Locale.ROOT);
        return n.startsWith("wlan")||n.startsWith("wifi")||n.startsWith("swlan")||n.startsWith("softap")
            ||n.matches("ap[0-9]+")||n.startsWith("p2p")||n.startsWith("wl");
    }
    private static String littleEndian(int ip){return ip==0?"":(ip&255)+"."+((ip>>>8)&255)+"."+((ip>>>16)&255)+"."+((ip>>>24)&255);}
    static LanNetwork find(WifiManager w){
        String wanted="",gateway="";
        try{if(w!=null&&w.getConnectionInfo()!=null)wanted=littleEndian(w.getConnectionInfo().getIpAddress());
            DhcpInfo d=w==null?null:w.getDhcpInfo();if(d!=null)gateway=littleEndian(d.gateway);
        }catch(Exception ignored){}
        LanNetwork fallback=null;
        try{
            Enumeration<NetworkInterface> interfaces=NetworkInterface.getNetworkInterfaces();
            if(interfaces==null)return null;
            while(interfaces.hasMoreElements()){
                NetworkInterface n=interfaces.nextElement();
                if(!n.isUp()||n.isLoopback())continue;
                for(InterfaceAddress a:n.getInterfaceAddresses()){
                    if(!(a.getAddress() instanceof Inet4Address)||a.getAddress().isLoopbackAddress())continue;
                    String ip=a.getAddress().getHostAddress();int prefix=a.getNetworkPrefixLength();
                    try{LanDiscoveryFrame.broadcast(LanFrame.ipv4(ip),prefix);}catch(IllegalArgumentException invalid){continue;}
                    if(ip.equals(wanted)){
                        String gw="";
                        try{if(LanFrame.sameSubnet(LanFrame.ipv4(ip),LanFrame.ipv4(gateway),prefix))gw=gateway;}catch(Exception ignored){}
                        return new LanNetwork(ip,prefix,gw,n.getName());
                    }
                    if(wifiInterface(n.getName())&&(fallback==null||n.getName().startsWith("ap")||n.getName().startsWith("softap")))
                        fallback=new LanNetwork(ip,prefix,"",n.getName());
                }
            }
        }catch(Exception ignored){}
        return fallback;
    }
}
