// SPDX-License-Identifier: GPL-3.0-only
package br.com.yuriphb.dmr;

import android.content.*;
import android.content.pm.*;
import android.os.Build;
import android.os.Handler;

/** Narrow OEM compatibility gate. Never accept an unrestricted implicit TX broadcast. */
final class NativePttProfile {
    static final String DOWN="unipro.hotkey.ptt.down",UP="unipro.hotkey.ptt.up";
    static final String PREF="nativeBmPtt";
    private static final String PLATFORM_PERMISSION="android.permission.DEVICE_POWER";
    static boolean deviceSupported(String device,int api){return "L809".equalsIgnoreCase(device)&&api==22;}
    static boolean platformSenderSupported(Context c){
        if(!deviceSupported(Build.DEVICE,Build.VERSION.SDK_INT))return false;
        try{
            PermissionInfo info=c.getPackageManager().getPermissionInfo(PLATFORM_PERMISSION,0);
            return "android".equals(info.packageName)&&
                (info.protectionLevel&PermissionInfo.PROTECTION_MASK_BASE)==PermissionInfo.PROTECTION_SIGNATURE;
        }catch(PackageManager.NameNotFoundException|RuntimeException e){return false;}
    }
    static boolean register(Context c,BroadcastReceiver r,Handler h){
        if(!platformSenderSupported(c))return false;
        IntentFilter f=new IntentFilter(DOWN);f.addAction(UP);
        try{c.registerReceiver(r,f,PLATFORM_PERMISSION,h);return true;}
        catch(RuntimeException e){return false;}
    }
    private NativePttProfile(){}
}
