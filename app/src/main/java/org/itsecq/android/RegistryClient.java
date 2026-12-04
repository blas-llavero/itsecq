// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;
import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;
import org.xmlpull.v1.XmlPullParser;

/** Read-only public release metadata, never downloads or installs artifacts. */
final class RegistryClient {
    static String source(String eco,String pkg){
        if("PyPI".equals(eco)&&PypiClient.valid(pkg))return "PyPI";
        if("npm".equals(eco)&&RegistryCoordinates.npm(pkg))return "npm";
        if("Maven".equals(eco)&&RegistryCoordinates.maven(pkg))return "Maven Central";
        return "";
    }
    static String query(String eco,String pkg)throws Exception{
        switch(source(eco,pkg)){
            case "PyPI":return PypiClient.query(pkg);
            case "npm":{
                JSONObject row=new JSONObject(new String(fetch(RegistryCoordinates.npmUrl(pkg),"application/json",2*1024*1024),StandardCharsets.UTF_8));
                String v=row.getString("version");
                if(!pkg.equals(row.getString("name"))||!RegistryCoordinates.version(v))throw new IOException("Metadata");
                return v;
            }
            case "Maven Central":return parseMaven(fetch(RegistryCoordinates.mavenUrl(pkg),"application/xml",2*1024*1024),pkg);
            default:throw new IOException("Unsupported registry");
        }
    }
    private static byte[] fetch(String url,String accept,int limit)throws IOException{
        HttpsURLConnection c=(HttpsURLConnection)new URL(url).openConnection();
        try{
            c.setInstanceFollowRedirects(false);c.setConnectTimeout(12000);c.setReadTimeout(35000);c.setUseCaches(false);
            c.setRequestProperty("Accept",accept);
            if(c.getResponseCode()!=200)throw new IOException("HTTP");
            try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){
                    if(Thread.currentThread().isInterrupted()||out.size()+n>limit)throw new IOException("Limit");
                    out.write(buf,0,n);
                }
                return out.toByteArray();
            }
        }finally{c.disconnect();}
    }
    static String parseMaven(byte[] xml,String coordinate)throws Exception{
        if(!RegistryCoordinates.maven(coordinate)||xml.length==0||xml.length>2*1024*1024)throw new IOException("Metadata");
        XmlPullParser x=android.util.Xml.newPullParser();
        x.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL,false);
        x.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES,false);
        x.setInput(new ByteArrayInputStream(xml),"UTF-8");
        String[] path=new String[24];String group=null,artifact=null,release=null;
        StringBuilder text=null;int field=0,fieldDepth=0,events=0;boolean root=false;
        for(int event=x.nextToken();event!=XmlPullParser.END_DOCUMENT;event=x.nextToken()){
            if(++events>100000||Thread.currentThread().isInterrupted())throw new IOException("Limit");
            int d=x.getDepth();
            if(d>=path.length||event==XmlPullParser.DOCDECL||event==XmlPullParser.ENTITY_REF)throw new IOException("XML");
            if(event==XmlPullParser.START_TAG){
                if(field!=0)throw new IOException("Nested metadata");
                path[d]=x.getName();
                if(d==1){if(root||!"metadata".equals(path[d]))throw new IOException("Root");root=true;}
                if(d==2&&"groupId".equals(path[d]))field=1;
                else if(d==2&&"artifactId".equals(path[d]))field=2;
                else if(d==3&&"versioning".equals(path[2])&&"release".equals(path[d]))field=3;
                if(field!=0){fieldDepth=d;text=new StringBuilder();}
            }else if(field!=0&&(event==XmlPullParser.TEXT||event==XmlPullParser.CDSECT||event==XmlPullParser.IGNORABLE_WHITESPACE)){
                String value=x.getText();if(value==null||text.length()+value.length()>256)throw new IOException("Field");
                text.append(value);
            }else if(event==XmlPullParser.END_TAG&&field!=0&&d==fieldDepth){
                String v=text.toString().trim();
                if(field==1){if(group!=null)throw new IOException("Duplicate");group=v;}
                if(field==2){if(artifact!=null)throw new IOException("Duplicate");artifact=v;}
                if(field==3){if(release!=null)throw new IOException("Duplicate");release=v;}
                field=0;text=null;
            }
        }
        if(!root||!coordinate.equals(group+":"+artifact)||!RegistryCoordinates.version(release)||release.toUpperCase(java.util.Locale.ROOT).endsWith("-SNAPSHOT"))throw new IOException("Release");
        return release;
    }
}
