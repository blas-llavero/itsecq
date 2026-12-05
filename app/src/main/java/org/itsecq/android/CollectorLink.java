// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

import java.io.*;
import java.net.*;
import java.security.*;
import java.security.cert.*;
import java.util.Locale;
import javax.net.ssl.*;

/** One explicitly authorized private-LAN pull; no global TLS settings are changed. */
final class CollectorLink {
    static boolean privateIpv4(String host){
        if(host==null||!host.matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}"))return false;
        String[] parts=host.split("\\.");int[] octets=new int[4];
        for(int i=0;i<4;i++){
            octets[i]=Integer.parseInt(parts[i]);
            if(octets[i]>255||!parts[i].equals(Integer.toString(octets[i])))return false;
        }
        return octets[0]==10||(octets[0]==172&&octets[1]>=16&&octets[1]<=31)||(octets[0]==192&&octets[1]==168);
    }
    static boolean hex64(String value){return value!=null&&value.matches("[0-9a-fA-F]{64}");}
    static byte[] pinBytes(String hex){
        if(!hex64(hex))throw new IllegalArgumentException("Invalid pin");
        byte[] bytes=new byte[32];for(int i=0;i<32;i++)bytes[i]=(byte)Integer.parseInt(hex.substring(i*2,i*2+2),16);return bytes;
    }
    static byte[] fetch(String ip,String pin,String token)throws Exception{
        if(!privateIpv4(ip)||!hex64(pin)||!hex64(token))throw new IOException("Invalid pairing");
        final byte[] expected=pinBytes(pin);
        X509TrustManager trust=new X509TrustManager(){
            @Override public X509Certificate[] getAcceptedIssuers(){return new X509Certificate[0];}
            @Override public void checkClientTrusted(X509Certificate[] chain,String auth)throws CertificateException{throw new CertificateException("Client trust unsupported");}
            @Override public void checkServerTrusted(X509Certificate[] chain,String auth)throws CertificateException{
                if(chain==null||chain.length==0)throw new CertificateException("Missing certificate");
                X509Certificate leaf=chain[0];leaf.checkValidity();
                try{
                    if(!MessageDigest.isEqual(expected,MessageDigest.getInstance("SHA-256").digest(leaf.getEncoded())))
                        throw new CertificateException("Certificate mismatch");
                }catch(NoSuchAlgorithmException e){throw new CertificateException(e);}
                boolean matched=false;
                java.util.Collection<java.util.List<?>> names=leaf.getSubjectAlternativeNames();
                if(names!=null)for(java.util.List<?> name:names)
                    if(name.size()>=2&&Integer.valueOf(7).equals(name.get(0))&&ip.equals(name.get(1)))matched=true;
                if(!matched)throw new CertificateException("Missing matching IP SAN");
            }
        };
        SSLContext ssl=SSLContext.getInstance("TLS");ssl.init(null,new TrustManager[]{trust},null);
        HttpsURLConnection connection=(HttpsURLConnection)new URL("https://"+ip+":8443/inventory").openConnection(Proxy.NO_PROXY);
        try{
            connection.setSSLSocketFactory(ssl.getSocketFactory());
            // Keep the platform HTTPS hostname verifier enabled in addition to the pin and IP SAN.
            connection.setInstanceFollowRedirects(false);connection.setUseCaches(false);
            connection.setConnectTimeout(5000);connection.setReadTimeout(10000);connection.setRequestMethod("GET");
            connection.setRequestProperty("Authorization","Bearer "+token.toLowerCase(Locale.ROOT));
            connection.setRequestProperty("Accept","application/json");
            if(connection.getResponseCode()!=200)throw new IOException("Transfer refused");
            String mime=connection.getContentType();
            if(mime==null||!mime.split(";",2)[0].trim().equalsIgnoreCase("application/json"))throw new IOException("Unexpected format");
            final int max=4*1024*1024;
            int declared=connection.getContentLength();if(declared<1||declared>max)throw new IOException("Size");
            try(InputStream input=connection.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] b=new byte[8192];int n;long start=System.nanoTime();
                while((n=input.read(b))!=-1){
                    if(Thread.currentThread().isInterrupted()||System.nanoTime()-start>30_000_000_000L||out.size()+n>max)throw new IOException("Size or timeout");
                    out.write(b,0,n);
                }
                if(out.size()!=declared)throw new IOException("Incomplete transfer");
                return out.toByteArray();
            }
        }finally{connection.disconnect();}
    }
}
