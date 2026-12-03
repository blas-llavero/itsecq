// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;
import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;

/** Public project metadata, never downloads or installs software. */
final class PypiClient {
    static boolean valid(String name){return name!=null&&name.length()<=150&&name.matches("[A-Za-z0-9](?:[A-Za-z0-9._-]*[A-Za-z0-9])?");}
    static String normalized(String name){return name.toLowerCase(java.util.Locale.ROOT).replaceAll("[-_.]+","-");}
    static String query(String name)throws Exception{
        if(!valid(name))throw new IOException("Package");
        HttpsURLConnection c=(HttpsURLConnection)new URL("https://pypi.org/pypi/"+normalized(name)+"/json").openConnection();
        try{
            c.setInstanceFollowRedirects(false);c.setConnectTimeout(12000);c.setReadTimeout(35000);c.setUseCaches(false);
            c.setRequestProperty("Accept","application/json");
            if(c.getResponseCode()!=200)throw new IOException("HTTP");
            try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){
                    if(Thread.currentThread().isInterrupted()||out.size()+n>8*1024*1024)throw new IOException("Limit");
                    out.write(buf,0,n);
                }
                JSONObject info=new JSONObject(out.toString("UTF-8")).getJSONObject("info");
                String returned=info.getString("name"),v=info.getString("version");
                if(!valid(returned)||!normalized(name).equals(normalized(returned))||!v.matches("[A-Za-z0-9][A-Za-z0-9._+!~-]{0,79}"))throw new IOException("Metadata");
                return v;
            }
        }finally{c.disconnect();}
    }
}
