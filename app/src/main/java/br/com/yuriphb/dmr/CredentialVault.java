// SPDX-License-Identifier: GPL-3.0-only
package br.com.yuriphb.dmr;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.KeyPairGeneratorSpec;
import android.util.Base64;
import br.com.yuriphb.dmr.core.Profile;
import br.com.yuriphb.dmr.core.Odtp;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Locale;
import javax.crypto.Cipher;
import javax.security.auth.x500.X500Principal;

/** Stores only ciphertext. An unavailable or locked AndroidKeyStore never falls back to plaintext. */
final class CredentialVault {
    private static final String ALIAS="yuriphb-dmr-hotspot-v1";
    interface KeyAccess { PublicKey publicKey() throws Exception; PrivateKey privateKey() throws Exception; }
    private final SharedPreferences data;
    private final KeyAccess keys;
    CredentialVault(Context context){this(context.getSharedPreferences("credential_v1",Context.MODE_PRIVATE),new AndroidKeys(context.getApplicationContext()));}
    CredentialVault(SharedPreferences data,KeyAccess keys){this.data=data;this.keys=keys;}
    static String binding(Profile p){
        try {
            String fields=p.callsign+"\n"+p.id+"\n"+p.host.toLowerCase(Locale.ROOT)+"\n"+p.port;
            return Base64.encodeToString(MessageDigest.getInstance("SHA-256").digest(fields.getBytes(StandardCharsets.UTF_8)),Base64.NO_WRAP);
        } catch(Exception e){throw new IllegalStateException("Binding",e);}
    }
    // A legacy Homebrew port is upgraded only for the SAME account and official BM host.
    private String storedBinding(Profile p){
        String actual=data.getString("binding","");
        if(actual.equals(binding(p)))return actual;
        if(p.port==Odtp.PORT&&p.host.toLowerCase(Locale.ROOT).endsWith(".brandmeister.network")){
            for(int old:new int[]{62031,62030})
                if(actual.equals(binding(new Profile(p.callsign,p.id,p.host,old,p.talkgroup))))return actual;
        }
        return null;
    }
    boolean hasFor(Profile p){return storedBinding(p)!=null&&!data.getString("ciphertext","").isEmpty();}
    boolean hasStored(){return !data.getString("ciphertext","").isEmpty();}
    synchronized void clear(){data.edit().remove("binding").remove("ciphertext").commit();}
    synchronized void clearIfMismatched(Profile p){if(hasStored()&&!hasFor(p))clear();}
    static final class VaultFailure extends GeneralSecurityException {
        final String stage;
        VaultFailure(String stage,Exception cause){super(stage,cause);this.stage=stage;}
    }
    static String reason(Exception e){return e instanceof VaultFailure?((VaultFailure)e).stage:e.getClass().getSimpleName();}
    private static byte[] rsa(int mode,Key key,byte[] input)throws Exception{
        Exception last=null;
        for(String provider:new String[]{null,"AndroidOpenSSL","AndroidKeyStoreBCWorkaround"}){
            try{
                Cipher c=provider==null?Cipher.getInstance("RSA/ECB/PKCS1Padding"):Cipher.getInstance("RSA/ECB/PKCS1Padding",provider);
                c.init(mode,key);return c.doFinal(input);
            }catch(Exception e){last=e;}
        }
        throw last==null?new GeneralSecurityException("RSA"):last;
    }
    synchronized void store(Profile p,String password)throws Exception{
        if(!MainActivity.validSecret(password))throw new IllegalArgumentException("Invalid password");
        String bind=binding(p);
        byte[] plain=(bind+"\n"+password).getBytes(StandardCharsets.UTF_8),verify=null;
        try {
            PublicKey publicKey;PrivateKey privateKey;
            try{publicKey=keys.publicKey();privateKey=keys.privateKey();}
            catch(Exception e){throw new VaultFailure("chave do Android",e);}
            byte[] encrypted;
            try{encrypted=rsa(Cipher.ENCRYPT_MODE,publicKey,plain);}
            catch(Exception e){throw new VaultFailure("criptografia",e);}
            try{verify=rsa(Cipher.DECRYPT_MODE,privateKey,encrypted);if(!MessageDigest.isEqual(plain,verify))throw new GeneralSecurityException();}
            catch(Exception e){throw new VaultFailure("teste de leitura",e);}
            String wrapped=Base64.encodeToString(encrypted,Base64.NO_WRAP);
            if(!data.edit().putString("binding",bind).putString("ciphertext",wrapped).commit())
                throw new VaultFailure("gravação",new IllegalStateException());
        }finally{Arrays.fill(plain,(byte)0);if(verify!=null)Arrays.fill(verify,(byte)0);}
    }
    synchronized String read(Profile p)throws Exception{
        String bind=storedBinding(p);
        if(bind==null||!hasFor(p))return null;
        byte[] plain;
        try{plain=rsa(Cipher.DECRYPT_MODE,keys.privateKey(),Base64.decode(data.getString("ciphertext",""),Base64.NO_WRAP));}
        catch(Exception e){throw new VaultFailure("leitura da chave",e);}
        try{
            String decoded=new String(plain,StandardCharsets.UTF_8), prefix=bind+"\n";
            if(!decoded.startsWith(prefix))throw new SecurityException("Profile mismatch");
            String password=decoded.substring(prefix.length());
            if(!MainActivity.validSecret(password))throw new SecurityException("Invalid password");
            return password;
        }finally{Arrays.fill(plain,(byte)0);}
    }
    private static final class AndroidKeys implements KeyAccess{
        private final Context context;
        AndroidKeys(Context c){context=c;}
        private KeyStore open()throws Exception{
            KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);return ks;
        }
        public PublicKey publicKey()throws Exception{
            KeyStore ks=open();
            if(!ks.containsAlias(ALIAS)){
                Calendar start=Calendar.getInstance(), end=Calendar.getInstance();end.add(Calendar.YEAR,25);
                KeyPairGeneratorSpec spec=new KeyPairGeneratorSpec.Builder(context)
                    .setAlias(ALIAS).setSubject(new X500Principal("CN=YuriPHB DMR"))
                    .setSerialNumber(BigInteger.ONE).setStartDate(start.getTime()).setEndDate(end.getTime())
                    .setKeySize(2048).build();
                KeyPairGenerator g=KeyPairGenerator.getInstance("RSA","AndroidKeyStore");g.initialize(spec);g.generateKeyPair();
                ks=open();
            }
            java.security.cert.Certificate cert=ks.getCertificate(ALIAS);
            if(cert==null)throw new GeneralSecurityException("Key unavailable");
            return cert.getPublicKey();
        }
        public PrivateKey privateKey()throws Exception{
            Key key=open().getKey(ALIAS,null);
            if(!(key instanceof PrivateKey))throw new GeneralSecurityException("Key unavailable");
            return (PrivateKey)key;
        }
    }
}
