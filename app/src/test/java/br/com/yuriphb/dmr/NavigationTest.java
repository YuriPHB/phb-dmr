// SPDX-License-Identifier: GPL-3.0-only
package br.com.yuriphb.dmr;

import android.content.Context;
import android.view.inputmethod.EditorInfo;
import android.os.Looper;
import java.security.*;
import br.com.yuriphb.dmr.core.Profile;
import android.content.Intent;
import android.provider.Settings;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.Button;
import android.text.method.PasswordTransformationMethod;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=22, qualifiers="w160dp-h128dp-mdpi")
public final class NavigationTest {
    private ActivityController<MainActivity> controller;
    private MainActivity a;
    @Before public void start(){
        RuntimeEnvironment.getApplication().getSharedPreferences("profile",Context.MODE_PRIVATE).edit().clear().commit();
        RuntimeEnvironment.getApplication().getSharedPreferences("credential_v1",Context.MODE_PRIVATE).edit().clear().commit();
        controller=Robolectric.buildActivity(MainActivity.class).setup();a=controller.get();
    }
    @After public void stop(){controller.pause().stop().destroy();}
    private View find(String tag){return a.getWindow().getDecorView().findViewWithTag(tag);}
    private void click(String tag){View v=find(tag);assertNotNull(tag,v);assertTrue(tag,v.performClick());}
    private void key(int keyCode){a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,keyCode));a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,keyCode));}
    @Test public void pureNavigationRouteTable(){assertEquals(62,NavigationRoutesChecks.run());}
    @Test public void navFits160x128(){
        ViewGroup root=(ViewGroup)((ViewGroup)a.findViewById(android.R.id.content)).getChildAt(0);
        root.measure(View.MeasureSpec.makeMeasureSpec(160,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(128,View.MeasureSpec.EXACTLY));root.layout(0,0,160,128);
        ViewGroup bar=(ViewGroup)find("bottom-nav");assertEquals(4,bar.getChildCount());assertTrue(bar.getBottom()<=128);
        for(int i=0;i<4;i++){View b=find("nav:"+i);assertTrue(b.getWidth()>20);assertTrue(b.getHeight()>16);assertTrue(b.getLeft()>=0);assertTrue(b.getRight()<=160);}
    }
    @Test public void compactPttEntirelyVisibleAndNativeOptionExists(){
        ViewGroup root=(ViewGroup)((ViewGroup)a.findViewById(android.R.id.content)).getChildAt(0);
        root.measure(View.MeasureSpec.makeMeasureSpec(160,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(128,View.MeasureSpec.EXACTLY));root.layout(0,0,160,128);
        View ptt=find("ptt"),scroll=find("content-scroll");
        assertTrue("PTT fits above navigation",ptt.getBottom()<=scroll.getHeight());
        assertTrue("Meter fits above navigation",find("ptt-meter").getBottom()<=scroll.getHeight());
        click("nav:3");assertNotNull(find("bm-native-ptt"));assertNotNull(find("about"));
    }
    @Test public void mainPttScreenCanScrollToDetails(){
        click("nav:0");assertTrue(find("ptt").isActivated());
        key(KeyEvent.KEYCODE_DPAD_DOWN);assertTrue(find("ptt-details").isActivated());
        key(KeyEvent.KEYCODE_DPAD_UP);assertTrue(find("ptt").isActivated());
    }
    @Test public void allNavigationButtonsAndBack(){
        click("nav:1");assertNotNull(find("wifi"));assertNotNull(find("dmr"));assertNotNull(find("lan"));
        click("nav:2");assertNotNull(find("apps-settings"));
        click("nav:3");assertNotNull(find("settings-wifi"));assertNotNull(find("diag"));
        click("diag");assertNotNull(find("diag-back"));a.onBackPressed();assertNotNull(find("settings-wifi"));
        click("nav:0");assertNotNull(find("ptt"));
    }
    @Test public void diagnosticsReturnsToExactOriginAndFocus(){
        click("nav:0");click("ptt-details");
        assertTrue(find("nav:0").isSelected());click("diag-back");
        assertTrue(find("ptt-details").isActivated());
        click("nav:1");click("radio-diag");assertTrue(find("nav:1").isSelected());
        a.onBackPressed();assertTrue(find("radio-diag").isActivated());
        click("nav:3");click("diag");a.onBackPressed();assertTrue(find("diag").isActivated());
    }
    @Test public void nestedApiReturnsToDiagnosticsThenOriginalTab(){
        click("nav:0");click("ptt-details");click("diag-api");
        assertTrue(find("nav:0").isSelected());click("tg-back");assertTrue(find("diag-api").isActivated());
        a.onBackPressed();assertTrue(find("ptt-details").isActivated());
        click("nav:3");click("diag");click("diag-api");a.onBackPressed();
        assertTrue(find("diag-api").isActivated());a.onBackPressed();assertTrue(find("diag").isActivated());
    }
    @Test public void explicitBackButtonsReturnAndRestoreRadioFocus(){
        click("nav:1");click("dmr");click("bm-back");assertTrue(find("dmr").isActivated());
        click("talkgroups");click("tg-back");assertTrue(find("talkgroups").isActivated());
        click("lan");click("lan-back");assertTrue(find("lan").isActivated());
        a.onBackPressed();assertTrue(find("ptt").isActivated());
    }
    @Test public void settingsTogglesKeepFocusWithoutRebuilding(){
        click("nav:3");
        for(String tag:new String[]{"tx-lock","meter-setting","beep-setting","eco-ui","loss-bip"}){
            Button old=(Button)find(tag);String initial=old.getText().toString();
            click(tag);assertSame(old,find(tag));assertTrue(old.isActivated());assertNotEquals(initial,old.getText().toString());
            click(tag);assertEquals(initial,old.getText().toString());
        }
    }
    @Test public void learningBackDoesNotExitApp(){
        click("nav:3");click("learn");assertNotNull(find("cancel-learn"));
        key(KeyEvent.KEYCODE_BACK);assertTrue(find("learn").isActivated());assertFalse(a.isFinishing());
        click("learn");click("cancel-learn");assertTrue(find("learn").isActivated());
    }
    @Test public void backFromMenuOnPttOnlyRestoresContent(){
        click("nav:0");key(KeyEvent.KEYCODE_MENU);a.onBackPressed();
        assertTrue(find("ptt").isActivated());assertFalse(a.isFinishing());
    }
    @Test public void horizontalKeyFromContentSelectsTabOnlyAfterOk(){
        click("nav:0");key(KeyEvent.KEYCODE_DPAD_RIGHT);assertNotNull(find("ptt"));assertTrue(find("nav:1").isActivated());
        key(KeyEvent.KEYCODE_DPAD_CENTER);assertNotNull(find("dmr"));
        key(KeyEvent.KEYCODE_DPAD_LEFT);assertNotNull(find("dmr"));key(KeyEvent.KEYCODE_DPAD_CENTER);assertNotNull(find("ptt"));
    }
    @Test public void okReleaseCannotActivateAnotherTabAfterPttPress(){
        click("nav:3");click("tx-lock");click("nav:0");
        a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_DPAD_CENTER));
        key(KeyEvent.KEYCODE_MENU);key(KeyEvent.KEYCODE_DPAD_RIGHT);
        assertTrue(find("nav:1").isActivated());
        a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,KeyEvent.KEYCODE_DPAD_CENTER));
        assertNotNull(find("ptt"));assertNull(find("dmr"));
        key(KeyEvent.KEYCODE_DPAD_CENTER);assertNotNull(find("dmr"));
        click("nav:3");click("tx-lock");
    }
    @Test public void lab16DialogsHaveExplicitDismissal(){
        click("nav:1");
        for(String tag:new String[]{"rx-history","private-contacts","radio-sms"}){
            click(tag);android.app.AlertDialog dialog=org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
            assertNotNull(dialog);assertTrue(dialog.isShowing());assertNotNull(dialog.getButton(android.content.DialogInterface.BUTTON_NEGATIVE));
            dialog.getButton(android.content.DialogInterface.BUTTON_NEGATIVE).performClick();
            assertNotNull(find(tag));
        }
        click("nav:3");click("updater");android.app.AlertDialog dialog=org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
        assertTrue(dialog.isShowing());dialog.getButton(android.content.DialogInterface.BUTTON_NEGATIVE).performClick();assertNotNull(find("updater"));
    }
    @Test public void physicalDpadMenuRightOkOpensRadio(){
        key(KeyEvent.KEYCODE_MENU);key(KeyEvent.KEYCODE_DPAD_RIGHT);key(KeyEvent.KEYCODE_DPAD_CENTER);
        assertNotNull("Rádio",find("wifi"));
    }
    @Test public void physicalVerticalKeysAndContent(){
        key(KeyEvent.KEYCODE_MENU);key(KeyEvent.KEYCODE_DPAD_DOWN);key(KeyEvent.KEYCODE_DPAD_CENTER);
        assertNotNull(find("dmr"));assertTrue(find("dmr").isActivated());
        key(KeyEvent.KEYCODE_DPAD_DOWN);assertTrue(find("talkgroups").isActivated());
        key(KeyEvent.KEYCODE_DPAD_CENTER);assertNotNull(find("tg-refresh"));
        key(KeyEvent.KEYCODE_MENU);key(KeyEvent.KEYCODE_DPAD_DOWN);key(KeyEvent.KEYCODE_DPAD_CENTER);
        assertNotNull(find("apps-settings"));
        key(KeyEvent.KEYCODE_MENU);key(KeyEvent.KEYCODE_DPAD_DOWN);key(KeyEvent.KEYCODE_DPAD_CENTER);
        assertNotNull(find("settings-wifi"));
        key(KeyEvent.KEYCODE_MENU);key(KeyEvent.KEYCODE_DPAD_DOWN);key(KeyEvent.KEYCODE_DPAD_CENTER);assertNotNull(find("ptt"));
        key(KeyEvent.KEYCODE_MENU);key(KeyEvent.KEYCODE_DPAD_UP);key(KeyEvent.KEYCODE_DPAD_CENTER);assertNotNull(find("settings-wifi"));
    }
    @Test public void compactFontAndMaskedPassword(){
        assertTrue(((Button)find("ptt")).getTextSize()>=17);
        assertTrue(((Button)find("nav:1")).getTextSize()>=12);
        click("nav:1");click("dmr");
        EditText password=(EditText)find("bm-password");assertTrue(password.getTransformationMethod() instanceof PasswordTransformationMethod);
        assertFalse(password.isSaveEnabled());assertTrue(password.getTextSize()>=15);
        assertNotNull(find("bm-connect"));assertNotNull(find("bm-disconnect"));
        ((EditText)find("callsign")).setText("PU0ABC");((EditText)find("dmrid")).setText("1234567");password.setText("fakeTestSecret");
        click("save-profile");
        assertFalse(RuntimeEnvironment.getApplication().getSharedPreferences("profile",Context.MODE_PRIVATE).getAll().toString().contains("fakeTestSecret"));
        a.onBackPressed();click("dmr");assertEquals("",((EditText)find("bm-password")).getText().toString());
    }
    @Test public void talkgroupPreferenceOffline(){
        click("nav:1");click("talkgroups");click("tg:724");
        assertEquals(724,RuntimeEnvironment.getApplication().getSharedPreferences("profile",Context.MODE_PRIVATE).getInt("tg",0));
        assertNotNull(find("tg-web"));
        assertNotNull(find("tg-manual"));assertNotNull(find("tg-clock"));assertNotNull(find("tg-favorites"));assertNotNull(find("tg-echo"));
    }
    @Test public void legacyRootsAreValidAndScoped() throws Exception {
        try(java.io.InputStream x1=a.getResources().openRawResource(R.raw.isrg_root_x1);
            java.io.InputStream x2=a.getResources().openRawResource(R.raw.isrg_root_x2)){
            javax.net.ssl.SSLSocketFactory f=br.com.yuriphb.dmr.core.BmTls.isrgFactory(x1,x2);
            assertNotSame(javax.net.ssl.HttpsURLConnection.getDefaultSSLSocketFactory(),f);
            try(javax.net.ssl.SSLSocket sock=(javax.net.ssl.SSLSocket)f.createSocket()){
                assertTrue(java.util.Arrays.asList(sock.getEnabledProtocols()).contains("TLSv1.2"));
                assertFalse(java.util.Arrays.asList(sock.getEnabledProtocols()).contains("TLSv1"));
            }
        }
    }
    @Test public void diagnosticsDateSettingsAndApiPage(){
        click("nav:3");click("diag");assertNotNull(find("diag-clock"));assertNotNull(find("diag-api"));
        click("diag-api");assertNotNull(find("tg-refresh"));click("tg-clock");
        assertEquals(Settings.ACTION_DATE_SETTINGS,shadowOf(a).getNextStartedActivity().getAction());
    }
    @Test public void invalidBmProfileLeavesVisibleReason(){
        click("nav:1");click("dmr");
        assertNotNull(find("bm-badge"));assertNotNull(find("bm-report"));
        click("bm-connect");
        assertTrue(((android.widget.TextView)find("bm-status")).getText().toString().contains("Perfil inválido"));
        assertTrue(((android.widget.TextView)find("bm-badge")).getText().toString().contains("Perfil inválido"));
        click("nav:0");assertEquals("BM offline",((android.widget.TextView)find("mode-label")).getText().toString());
        assertTrue(((android.widget.TextView)find("ptt-status")).getText().toString().contains("Perfil inválido"));
        assertEquals("TESTE MIC",((Button)find("ptt")).getText().toString());
        assertTrue(RuntimeEnvironment.getApplication().getSharedPreferences("profile",Context.MODE_PRIVATE).getString("bmTrace","").contains("Perfil inválido"));
    }
    @Test public void missingPasswordIsNotAConnectedSession(){
        click("nav:1");click("dmr");
        ((EditText)find("callsign")).setText("PU0ABC");((EditText)find("dmrid")).setText("1234567");
        click("bm-connect");
        assertTrue(((android.widget.TextView)find("bm-badge")).getText().toString().contains("ausente"));
        assertTrue(((android.widget.TextView)find("bm-status")).getText().toString().contains("ausente"));
    }
    @Test public void wifiIntentAndSettings(){
        click("nav:1");click("wifi");Intent i=shadowOf(a).getNextStartedActivity();assertNotNull(i);assertEquals(Settings.ACTION_WIFI_SETTINGS,i.getAction());
        click("nav:3");click("settings-system");assertEquals(Settings.ACTION_SETTINGS,shadowOf(a).getNextStartedActivity().getAction());
    }
    @Test public void profileSaveAndRestore(){
        click("nav:1");click("dmr");
        ((EditText)find("callsign")).setText("PU0ABC");((EditText)find("dmrid")).setText("1234567");
        ((EditText)find("tg")).setText("724");click("save-profile");a.onBackPressed();click("dmr");
        assertEquals("PU0ABC",((EditText)find("callsign")).getText().toString());
        assertEquals("1234567",((EditText)find("dmrid")).getText().toString());
    }
    private Intent proposed(){
        return new Intent(MainActivity.IMPORT_ACTION).putExtra("callsign","PU0ABC")
            .putExtra("id",1234567).putExtra("host","7242.master.brandmeister.network")
            .putExtra("port",54006).putExtra("tg",724);
    }
    @Test public void adbProfileColdStartNeedsLocalConfirmation(){
        controller.pause().stop().destroy();
        controller=Robolectric.buildActivity(MainActivity.class,proposed()).setup();a=controller.get();
        assertNotNull(find("import-preview"));assertNotNull(find("import-confirm"));
        assertTrue(find("import-preview").isActivated());
        assertFalse(RuntimeEnvironment.getApplication().getSharedPreferences("profile",Context.MODE_PRIVATE).contains("id"));
        key(KeyEvent.KEYCODE_DPAD_DOWN);assertTrue(find("import-confirm").isActivated());key(KeyEvent.KEYCODE_DPAD_CENTER);
        assertEquals(1234567,RuntimeEnvironment.getApplication().getSharedPreferences("profile",Context.MODE_PRIVATE).getInt("id",0));
        assertEquals("PU0ABC",((EditText)find("callsign")).getText().toString());
        assertEquals("1234567",((EditText)find("dmrid")).getText().toString());
        assertTrue(find("bm-password").isActivated());
        assertEquals("",((EditText)find("bm-password")).getText().toString());
    }
    @Test public void adbWarmImportCancelAndRejectUntrustedValues(){
        a.onNewIntent(proposed());assertNotNull(find("import-confirm"));click("import-cancel");
        assertNull(find("import-preview"));
        a.onNewIntent(proposed().putExtra("host","evil.invalid"));assertNull(find("import-confirm"));
        a.onNewIntent(proposed().putExtra("password","TestOnly"));assertNull(find("import-confirm"));
        a.onNewIntent(proposed().putExtra("id",12));assertNull(find("import-confirm"));
        assertFalse(RuntimeEnvironment.getApplication().getSharedPreferences("profile",Context.MODE_PRIVATE).contains("id"));
    }
    @Test public void originalKeyboardAndMask(){
        a.onNewIntent(proposed());click("import-confirm");EditText password=(EditText)find("bm-password");
        assertTrue(password.isActivated());assertTrue(password.getTransformationMethod() instanceof PasswordTransformationMethod);
        password.setText("Test@42");
        password.onEditorAction(EditorInfo.IME_ACTION_DONE);
        assertEquals("Test@42",password.getText().toString());
        assertTrue(find("show-password").isActivated());
        click("show-password");assertNull(password.getTransformationMethod());assertEquals("Test@42",password.getText().toString());
        click("show-password");assertTrue(password.getTransformationMethod() instanceof PasswordTransformationMethod);
        assertTrue(MainActivity.validSecret("Test@42"));assertFalse(MainActivity.validSecret("bad space"));
        assertFalse(RuntimeEnvironment.getApplication().getSharedPreferences("profile",Context.MODE_PRIVATE).getAll().toString().contains("Test@42"));
        assertNotNull(find("status-telemetry"));
    }
    private CredentialVault testVault()throws Exception{
        KeyPairGenerator g=KeyPairGenerator.getInstance("RSA");g.initialize(2048);KeyPair pair=g.generateKeyPair();
        return new CredentialVault(RuntimeEnvironment.getApplication().getSharedPreferences("credential_v1",Context.MODE_PRIVATE),
            new CredentialVault.KeyAccess(){public PublicKey publicKey(){return pair.getPublic();}public PrivateKey privateKey(){return pair.getPrivate();}});
    }
    @Test public void encryptedVaultBindsAccountAndForgets()throws Exception{
        CredentialVault v=testVault();Profile p=new Profile("PU0ABC",1234567,"7242.master.brandmeister.network",54006,724);
        v.store(p,"Test@42");assertTrue(v.hasFor(p));assertEquals("Test@42",v.read(p));
        assertFalse(RuntimeEnvironment.getApplication().getSharedPreferences("credential_v1",Context.MODE_PRIVATE).getAll().toString().contains("Test@42"));
        assertNull(v.read(new Profile("PU0ABC",1234568,p.host,p.port,724)));
        assertNull(v.read(new Profile("PU0ABC",p.id,"7241.master.brandmeister.network",p.port,724)));
        assertEquals("Test@42",v.read(new Profile(p.callsign,p.id,p.host,p.port,91)));
        v.clear();assertNull(v.read(p));
    }
    @Test public void legacyBmPortRetainsEncryptedPasswordOnlyForSameAccount()throws Exception{
        CredentialVault v=testVault();
        Profile old=new Profile("PU0ABC",1234567,"7242.master.brandmeister.network",62031,724);
        v.store(old,"Test@42");
        Profile upgraded=new Profile(old.callsign,old.id,old.host,54006,724);
        v.clearIfMismatched(upgraded);
        assertTrue(v.hasFor(upgraded));assertEquals("Test@42",v.read(upgraded));
        assertNull(v.read(new Profile(old.callsign,old.id+1,old.host,54006,724)));
        assertNull(v.read(new Profile(old.callsign,old.id,"7241.master.brandmeister.network",54006,724)));
        assertEquals(54006,MainActivity.terminalPort(62031));
        assertEquals(54006,MainActivity.terminalPort(62030));
        assertEquals(12345,MainActivity.terminalPort(12345));
    }
    @Test public void oldSavedProfileMigratesPortWithoutLosingAccount(){
        RuntimeEnvironment.getApplication().getSharedPreferences("profile",Context.MODE_PRIVATE).edit()
            .putString("callsign","PU0ABC").putInt("id",1234567).putInt("port",62031)
            .putString("host","7242.master.brandmeister.network").putInt("tg",724).commit();
        controller.pause().stop().destroy();controller=Robolectric.buildActivity(MainActivity.class).setup();a=controller.get();
        click("nav:1");click("dmr");
        assertEquals("54006",((EditText)find("port")).getText().toString());
        assertEquals("1234567",((EditText)find("dmrid")).getText().toString());
        assertEquals("PU0ABC",((EditText)find("callsign")).getText().toString());
    }
    @Test public void oldAdbProfileMigratesPortBeforeConfirmation(){
        a.onNewIntent(proposed().putExtra("port",62031));click("import-confirm");
        assertEquals("54006",((EditText)find("port")).getText().toString());
    }
    @Test public void noPlaintextFallbackWhenKeyUnavailable()throws Exception{
        CredentialVault v=new CredentialVault(RuntimeEnvironment.getApplication().getSharedPreferences("credential_v1",Context.MODE_PRIVATE),
            new CredentialVault.KeyAccess(){public PublicKey publicKey()throws Exception{throw new GeneralSecurityException();}public PrivateKey privateKey()throws Exception{throw new GeneralSecurityException();}});
        Profile p=new Profile("PU0ABC",1234567,"7242.master.brandmeister.network",54006,724);
        try{v.store(p,"Test@42");fail();}catch(GeneralSecurityException expected){}
        assertFalse(v.hasStored());
    }
    @Test public void rememberOptInPersistsEncryptedFromProfile()throws Exception{
        CredentialVault v=testVault();a.vault=v;a.onNewIntent(proposed());click("import-confirm");
        EditText pass=(EditText)find("bm-password");pass.setText("Test@42");pass.onEditorAction(EditorInfo.IME_ACTION_DONE);
        click("remember-password");click("save-profile");
        Profile p=new Profile("PU0ABC",1234567,"7242.master.brandmeister.network",54006,724);
        long deadline=System.currentTimeMillis()+5000;
        while(!v.hasFor(p)&&System.currentTimeMillis()<deadline){Thread.sleep(20);shadowOf(Looper.getMainLooper()).idle();}
        shadowOf(Looper.getMainLooper()).idle();assertTrue(v.hasFor(p));assertEquals("Test@42",v.read(p));
        assertEquals("Test@42",pass.getText().toString());
        assertFalse(RuntimeEnvironment.getApplication().getSharedPreferences("credential_v1",Context.MODE_PRIVATE).getAll().toString().contains("Test@42"));
    }
    @Test public void revealPreviouslySavedPasswordByExplicitAction()throws Exception{
        CredentialVault v=testVault();a.vault=v;
        Profile p=new Profile("PU0ABC",1234567,"7242.master.brandmeister.network",54006,724);
        v.store(p,"Test@42");a.onNewIntent(proposed());click("import-confirm");
        EditText pass=(EditText)find("bm-password");assertEquals("",pass.getText().toString());
        click("show-password");
        long deadline=System.currentTimeMillis()+5000;
        while(pass.length()==0&&System.currentTimeMillis()<deadline){Thread.sleep(20);shadowOf(Looper.getMainLooper()).idle();}
        assertEquals("Test@42",pass.getText().toString());assertNull(pass.getTransformationMethod());
        click("show-password");assertTrue(pass.getTransformationMethod() instanceof PasswordTransformationMethod);
    }
    @Test public void recognizesWifiAndHotspotInterfaces(){
        assertTrue(LanNetwork.wifiInterface("wlan0"));assertTrue(LanNetwork.wifiInterface("ap0"));
        assertTrue(LanNetwork.wifiInterface("softap0"));assertTrue(LanNetwork.wifiInterface("p2p0"));
        assertFalse(LanNetwork.wifiInterface("rmnet0"));assertFalse(LanNetwork.wifiInterface("tun0"));
    }
    @Test public void lanPageVisibleWithoutNetwork(){
        click("nav:1");click("lan");assertNotNull(find("lan-peer"));assertNotNull(find("lan-port"));assertNotNull(find("lan-scan"));assertNotNull(find("lan-auto"));assertNotNull(find("lan-ap"));assertNotNull(find("lan-start"));assertNotNull(find("lan-stop"));
        click("lan-stop");click("lan-home");assertNotNull(find("ptt"));
    }
}


