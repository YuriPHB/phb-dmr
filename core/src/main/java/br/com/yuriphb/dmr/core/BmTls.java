// SPDX-License-Identifier: GPL-3.0-only
package br.com.yuriphb.dmr.core;

import java.io.*;
import java.net.*;
import java.security.*;
import java.security.cert.*;
import java.util.*;
import javax.net.ssl.*;

/** HTTPS only; never disables certificate or hostname verification. */
public final class BmTls {
    private BmTls() {}
    public static final String ENDPOINT="https://api.brandmeister.network/v2/talkgroup";
    private static final String[] FINGERPRINTS={
        "96bcec06264976f37460779acf28c5a7cfe8a3c0aae11a8ffcee05c0bddf08c6",
        "69729b8e15a86efc177a57afb7171dfc64add28c2fca8cf1507e34453ccb1470"
    };
    public static SSLSocketFactory systemFactory() throws GeneralSecurityException {
        SSLContext c=SSLContext.getInstance("TLS");
        c.init(null,null,null);
        return new ModernFactory(c.getSocketFactory());
    }
    /** Scoped fallback; these two CA roots are checked against published SHA-256 fingerprints. */
    public static SSLSocketFactory isrgFactory(InputStream x1,InputStream x2)
            throws GeneralSecurityException, IOException {
        KeyStore store=KeyStore.getInstance(KeyStore.getDefaultType());
        store.load(null,null);
        CertificateFactory cf=CertificateFactory.getInstance("X.509");
        InputStream[] inputs={x1,x2};
        for(int i=0;i<inputs.length;i++){
            X509Certificate cert=(X509Certificate)cf.generateCertificate(inputs[i]);
            StringBuilder hex=new StringBuilder();
            for(byte b:MessageDigest.getInstance("SHA-256").digest(cert.getEncoded()))
                hex.append(String.format(Locale.ROOT,"%02x",b&255));
            if(!FINGERPRINTS[i].equals(hex.toString())||cert.getBasicConstraints()<0)
                throw new CertificateException("Unexpected CA root");
            store.setCertificateEntry("isrg-"+i,cert);
        }
        TrustManagerFactory tm=TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        tm.init(store);
        SSLContext c=SSLContext.getInstance("TLS");
        c.init(null,tm.getTrustManagers(),null);
        return new ModernFactory(c.getSocketFactory());
    }
    public static boolean canRetryWithRoots(Throwable error,int sdk){
        if(sdk>=26||!(error instanceof SSLHandshakeException))return false;
        // Retry a certificate-chain failure; the second handshake is independently verified.
        for(Throwable t=error;t!=null;t=t.getCause()){
            if(t instanceof CertificateExpiredException||t instanceof CertificateNotYetValidException)
                return false;
            if(t.getCause()==t)break;
        }
        return true;
    }
    public static String failure(Throwable error){
        for(Throwable t=error;t!=null;t=t.getCause()){
            if(t instanceof CertificateExpiredException||t instanceof CertificateNotYetValidException)
                return "Certificado/data inválida";
            if(t.getCause()==t)break;
        }
        if(error instanceof SSLPeerUnverifiedException)return "Identidade TLS inválida";
        if(error instanceof SSLHandshakeException)return "TLS: falha de confiança/handshake";
        if(error instanceof SSLException)return "TLS: protocolo ou conexão";
        if(error instanceof UnknownHostException)return "Erro DNS";
        if(error instanceof SocketTimeoutException)return "Sem resposta";
        return "Erro de rede";
    }
    private static final class ModernFactory extends SSLSocketFactory {
        private final SSLSocketFactory delegate;
        ModernFactory(SSLSocketFactory delegate){this.delegate=delegate;}
        private Socket secure(Socket raw) throws IOException {
            try{
                SSLSocket s=(SSLSocket)raw;
                ArrayList<String> allowed=new ArrayList<>();
                for(String p:s.getSupportedProtocols())if("TLSv1.2".equals(p)||"TLSv1.3".equals(p))allowed.add(p);
                if(allowed.isEmpty())throw new SSLException("TLS 1.2 indisponível");
                s.setEnabledProtocols(allowed.toArray(new String[0]));
                return s;
            }catch(IOException|RuntimeException e){try{raw.close();}catch(IOException ignored){}throw e;}
        }
        @Override public String[] getDefaultCipherSuites(){return delegate.getDefaultCipherSuites();}
        @Override public String[] getSupportedCipherSuites(){return delegate.getSupportedCipherSuites();}
        @Override public Socket createSocket() throws IOException{return secure(delegate.createSocket());}
        @Override public Socket createSocket(Socket s,String host,int port,boolean autoClose)throws IOException{return secure(delegate.createSocket(s,host,port,autoClose));}
        @Override public Socket createSocket(String host,int port)throws IOException{return secure(delegate.createSocket(host,port));}
        @Override public Socket createSocket(String host,int port,InetAddress local,int localPort)throws IOException{return secure(delegate.createSocket(host,port,local,localPort));}
        @Override public Socket createSocket(InetAddress host,int port)throws IOException{return secure(delegate.createSocket(host,port));}
        @Override public Socket createSocket(InetAddress host,int port,InetAddress local,int localPort)throws IOException{return secure(delegate.createSocket(host,port,local,localPort));}
    }
}
