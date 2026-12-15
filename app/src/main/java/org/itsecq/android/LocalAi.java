// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

import java.net.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

/** Optional connection to an administrator-managed Ollama server. No cloud fallback. */
final class LocalAi {
    // Approved upstream model families, not a cryptographic attestation of remote weights.
    static final String[] ALLOWED={"olmo-3.1:32b-instruct","olmo-3:7b-instruct","olmo2:7b"};
    static final class Model {
        final String name,digest;
        Model(String name,String digest){this.name=name;this.digest=digest;}
    }
    static String endpoint(String text)throws Exception{
        URI u=new URI(text.trim());
        if(!"https".equalsIgnoreCase(u.getScheme())||u.getHost()==null||u.getUserInfo()!=null||
            u.getRawQuery()!=null||u.getRawFragment()!=null||!(u.getRawPath().isEmpty()||"/".equals(u.getRawPath())))throw new IOException("ENDPOINT");
        String h=u.getHost().toLowerCase(Locale.ROOT);
        if(h.equals("ollama.com")||h.endsWith(".ollama.com")||h.equals("openai.com")||h.endsWith(".openai.com"))throw new IOException("ENDPOINT");
        if(u.getPort()==0||u.getPort()>65535)throw new IOException("ENDPOINT");
        return new URI("https",null,u.getHost(),u.getPort(),null,null,null).toASCIIString();
    }
    private static JSONObject request(String base,String path,JSONObject body)throws Exception{
        HttpsURLConnection c=(HttpsURLConnection)new URL(endpoint(base)+path).openConnection(Proxy.NO_PROXY);
        try{
            c.setInstanceFollowRedirects(false);c.setConnectTimeout(10000);c.setReadTimeout(body==null?15000:180000);
            c.setUseCaches(false);c.setRequestProperty("Accept","application/json");
            if(body!=null){c.setRequestMethod("POST");c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json");
                byte[] bytes=body.toString().getBytes(StandardCharsets.UTF_8);c.setFixedLengthStreamingMode(bytes.length);
                try(OutputStream out=c.getOutputStream()){out.write(bytes);}}
            SourceQuality.requireSuccess(c.getResponseCode());
            try(InputStream in=c.getInputStream()){return SourcePayload.readObject(in,262144);}
        }finally{c.disconnect();}
    }
    static List<Model> models(String base)throws Exception{
        JSONArray rows=request(base,"/api/tags",null).getJSONArray("models");
        if(rows.length()>1000)throw new IOException("LIMIT");
        List<Model> result=new ArrayList<>();
        for(String approved:ALLOWED)for(int i=0;i<rows.length();i++){
            JSONObject row=rows.getJSONObject(i);
            String name=row.optString("name"),digest=row.optString("digest");
            if(approved.equals(name)&&digest.matches("(?:sha256:)?[0-9a-f]{64}")&&
                row.optString("remote_host").isEmpty()&&row.optString("remote_model").isEmpty()){
                result.add(new Model(name,digest));break;
            }
        }
        return result;
    }
    static Model select(List<Model> list,String preference){
        if("auto".equals(preference))return list.isEmpty()?null:list.get(0);
        for(Model m:list)if(m.name.equals(preference))return m;return null;
    }
    static String generate(String base,Model expected,String language,String control)throws Exception{
        Model current=select(models(base),expected.name);
        if(current==null||!current.digest.equals(expected.digest))throw new IOException("MODEL_CHANGED");
        JSONObject body=new JSONObject().put("model",current.name).put("stream",false)
            .put("system","You are a defensive cybersecurity audit assistant. Give generic verification steps, evidence to collect and remediation suggestions. Never claim a real control has been tested or passed. Do not provide exploitation instructions.")
            .put("prompt","Respond in "+language+". Audit control: "+control)
            .put("options",new JSONObject().put("num_predict",900).put("temperature",0.2));
        JSONObject answer=request(base,"/api/generate",body);
        return validatedOutput(answer,current.name);
    }
    static String validatedOutput(JSONObject answer,String model)throws IOException{
        if(!Boolean.TRUE.equals(answer.opt("done"))||!model.equals(answer.opt("model")))throw new IOException("INCOMPLETE");
        Object response=answer.opt("response");
        if(!(response instanceof String))throw new IOException("INCOMPLETE");
        Object reason=answer.opt("done_reason");
        if(reason!=null&&!"stop".equals(reason))throw new IOException("INCOMPLETE");
        String output=((String)response).trim();
        if(output.isEmpty()||output.length()>24000)throw new IOException("LIMIT");
        return output;
    }
}
