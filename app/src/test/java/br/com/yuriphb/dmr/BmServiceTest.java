// SPDX-License-Identifier: GPL-3.0-only
package br.com.yuriphb.dmr;
import android.content.*;
import android.os.Looper;
import br.com.yuriphb.dmr.core.Profile;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.android.controller.ServiceController;
import org.robolectric.annotation.Config;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=22,qualifiers="w160dp-h128dp-mdpi")
public final class BmServiceTest {
    @Test public void radioIdMatchesExactlyAndHasSafeFallback() throws Exception{
        assertEquals("PU8ABC",RadioIdDirectory.parse(7240001,"{\"results\":[{\"id\":7240002,\"callsign\":\"WRONG\"},{\"id\":7240001,\"callsign\":\"pu8abc\"}]}"));
        assertEquals("",RadioIdDirectory.parse(7240001,"{\"results\":[{\"id\":7240002,\"callsign\":\"PU8ABC\"}]}"));
        assertEquals("",RadioIdDirectory.parse(7240001,"{\"results\":[{\"id\":7240001,\"callsign\":\"<bad>\"}]}"));
    }
    @Test public void radioIdParsesNameForExactIdAndCachePersists() throws Exception{
        RadioIdDirectory.Identity identity=RadioIdDirectory.parseIdentity(7240001,
            "{\"results\":[{\"id\":7240002,\"callsign\":\"WRONG\"},{\"id\":7240001,\"callsign\":\"pu8abc\",\"fname\":\"Ana\",\"surname\":\"Teste\"}]}");
        assertEquals("PU8ABC",identity.call);assertEquals("Ana Teste",identity.name);
        assertTrue(RadioIdDirectory.parseIdentity(7240003,"{\"results\":[]}").empty());
        Context app=RuntimeEnvironment.getApplication();
        SharedPreferences prefs=app.getSharedPreferences("radioid-cache",Context.MODE_PRIVATE);
        org.json.JSONArray rows=new org.json.JSONArray().put(new org.json.JSONObject().put("id",7240001)
            .put("call",identity.call).put("name",identity.name).put("until",System.currentTimeMillis()+60000));
        prefs.edit().putString("entries",rows.toString()).commit();
        try(RadioIdDirectory directory=new RadioIdDirectory(app)){
            final RadioIdDirectory.Identity[] resolved={null};directory.resolve(7240001,value->resolved[0]=value);
            assertNotNull(resolved[0]);assertEquals("Ana Teste",resolved[0].name);
        }finally{prefs.edit().clear().commit();}
    }
    @Test public void rxHistoryIsBoundedAndCanBeEnrichedAndCleared(){
        Context app=RuntimeEnvironment.getApplication();ReceiveHistory h=new ReceiveHistory(app);h.clear();
        for(int i=0;i<102;i++)h.add(1000L+i,7240001+i,724,true,"","");
        assertEquals(100,new ReceiveHistory(app).lines().length);
        String token=h.add(3000,7241000,724,true,"","");
        assertTrue(h.lines()[0].contains("7241000"));
        h.enrich(token,"PU8ABC","Ana Teste");assertTrue(h.lines()[0].contains("Ana Teste"));
        h.clear();h.enrich(token,"PU8ABC","Ana Teste");assertEquals(0,h.lines().length);
    }
    @Test public void historyUnknownLateIdAndTxArePreserved(){
        Context app=RuntimeEnvironment.getApplication();ReceiveHistory h=new ReceiveHistory(app);h.clear();
        String token=h.add(1000,0,724,true,"","");
        assertTrue(h.lines()[0].contains("sem ID"));
        h.identify(token,7240001,724,true,"PU8ABC");h.finish(token,4500);
        assertEquals(1,h.lines().length);assertTrue(h.lines()[0].contains("PU8ABC"));assertTrue(h.lines()[0].contains("4s"));
        h.add(2000,7240002,724,true,"PU8DEF","",true);
        assertTrue(h.lines()[0].contains("TX"));assertTrue(h.csv().contains("PU8ABC"));
    }
    @Test public void updaterTrustBoundary()throws Exception{
        assertTrue(UpdateManager.releaseAsset("https://github.com/YuriPHB/phb-dmr/releases/download/v1.0/PHB-DMR.apk"));
        assertFalse(UpdateManager.releaseAsset("http://github.com/YuriPHB/phb-dmr/releases/download/x/a"));
        assertFalse(UpdateManager.releaseAsset("https://github.com/other/app/releases/download/x/a"));
        java.security.KeyPairGenerator k=java.security.KeyPairGenerator.getInstance("RSA");k.initialize(2048);java.security.KeyPair pair=k.generateKeyPair();
        byte[] data="signed-manifest".getBytes(StandardCharsets.UTF_8);
        java.security.Signature signer=java.security.Signature.getInstance("SHA256withRSA");signer.initSign(pair.getPrivate());signer.update(data);byte[] sig=signer.sign();
        assertTrue(UpdateManager.signatureValid(data,sig,pair.getPublic()));data[0]^=1;assertFalse(UpdateManager.signatureValid(data,sig,pair.getPublic()));
    }
    @Test public void nativeProfileIsRestrictedToKnownLegacyRadio(){
        assertTrue(NativePttProfile.deviceSupported("L809",22));
        assertTrue(NativePttProfile.deviceSupported("l809",22));
        assertFalse(NativePttProfile.deviceSupported("L809",23));
        assertFalse(NativePttProfile.deviceSupported("other",22));
        assertFalse(NativePttProfile.deviceSupported("other",35));
        assertFalse(BmService.nativeMode());
    }
    @Test public void retriesHaveBoundedBackoff(){
        assertEquals(10000L,BmService.retryDelay(1));
        assertEquals(40000L,BmService.retryDelay(3));
        assertEquals(120000L,BmService.retryDelay(6));
    }
    private static void reply(DatagramSocket socket,DatagramPacket client,int type,byte[] payload)throws Exception{
        byte[] frame=ByteBuffer.allocate(18+payload.length).order(ByteOrder.LITTLE_ENDIAN)
            .put("REWIND01".getBytes(StandardCharsets.US_ASCII)).putShort((short)type)
            .putShort((short)0).putInt(10+type).putShort((short)payload.length).put(payload).array();
        socket.send(new DatagramPacket(frame,frame.length,client.getAddress(),client.getPort()));
    }
    @Test public void activityExitDoesNotStopTerminal() throws Exception{
        Context app=RuntimeEnvironment.getApplication();
        ActivityController<MainActivity> screen=Robolectric.buildActivity(MainActivity.class).setup();
        try(DatagramSocket master=new DatagramSocket(0,InetAddress.getLoopbackAddress())){
            master.setSoTimeout(4000);
            byte[] credential="testonly".getBytes(StandardCharsets.US_ASCII);
            BmService.start(screen.get(),new Profile("PU0ABC",7241234,"127.0.0.1",master.getLocalPort(),724),credential);
            Intent launched=shadowOf(RuntimeEnvironment.getApplication()).getNextStartedService();
            assertNotNull(launched);assertNull(launched.getExtras());assertTrue(BmService.active());assertFalse(BmService.ready());
            ServiceController<BmService> controller=Robolectric.buildService(BmService.class).create();
            try{
                controller.get().onStartCommand(launched,0,1);
                DatagramPacket request=new DatagramPacket(new byte[512],512);master.receive(request);
                assertTrue(BmService.active());
                reply(master,request,2,new byte[]{1,2,3,4}); // Challenge
                request.setLength(512);master.receive(request); // authentication proof
                reply(master,request,0,new byte[0]); // authenticated keepalive
                request.setLength(512);master.receive(request); // config
                request.setLength(512);master.receive(request); // group subscription
                long deadline=System.currentTimeMillis()+3000;
                while(!BmService.ready()&&System.currentTimeMillis()<deadline){
                    shadowOf(Looper.getMainLooper()).idle();Thread.sleep(10);
                }
                assertTrue("loopback master authenticated",BmService.ready());
                screen.pause().stop().destroy();
                assertTrue("session independent of activity",BmService.active());assertTrue(BmService.ready());
                screen=Robolectric.buildActivity(MainActivity.class).setup();
                assertTrue(BmService.active());assertTrue("authenticated session survives new activity",BmService.ready());
                BmService.stop(app,"BM offline: desconectado pelo usuário");
                assertFalse(BmService.active());assertFalse(BmService.ready());
                assertFalse(app.getSharedPreferences("profile",Context.MODE_PRIVATE).getAll().toString().contains("testonly"));
            }finally{controller.destroy();}
        }finally{screen.pause().stop().destroy();shadowOf(Looper.getMainLooper()).idle();}
    }
}
