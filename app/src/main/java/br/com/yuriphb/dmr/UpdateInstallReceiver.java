// SPDX-License-Identifier: GPL-3.0-only
package br.com.yuriphb.dmr;
import android.content.*;
import android.content.pm.PackageInstaller;
import android.widget.Toast;

/** Private result endpoint; Android owns the confirmation UI. */
public final class UpdateInstallReceiver extends BroadcastReceiver{
    @Override public void onReceive(Context c,Intent intent){
        int result=intent.getIntExtra(PackageInstaller.EXTRA_STATUS,PackageInstaller.STATUS_FAILURE);
        if(result==PackageInstaller.STATUS_PENDING_USER_ACTION){
            if(BmService.active()){UpdateManager.cancelInstall(c);return;}
            Intent confirm=intent.getParcelableExtra(Intent.EXTRA_INTENT);
            if(confirm!=null)try{c.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));}catch(RuntimeException e){UpdateManager.cancelInstall(c);Toast.makeText(c,"Confirmação indisponível: use o instalador BAT",Toast.LENGTH_LONG).show();}
        }else{UpdateManager.clearInstall(c);Toast.makeText(c,result==PackageInstaller.STATUS_SUCCESS?"Atualização concluída":"Atualização não instalada",Toast.LENGTH_LONG).show();}
    }
}
