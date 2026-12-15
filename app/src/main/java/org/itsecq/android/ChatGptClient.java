// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import org.json.*;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import javax.net.ssl.HttpsURLConnection;
import java.io.*;
import java.math.BigInteger;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.spec.RSAPublicKeySpec;
import java.util.*;
import java.util.regex.*;

/** Experimental official Sign in with ChatGPT OSS flow. No API keys or web-session scraping. */
final class ChatGptClient {
    private static final String AUTH="https://auth.openai.com", API="https://api.openai.com/v1";
    private static final String TOKEN=AUTH+"/api/accounts/oauth/token";
    private static final String KEY="itsecq_chatgpt_v1";
    private static final String SCOPE="chatgpt.tokens.use.direct";
    private static final SecureRandom RNG=new SecureRandom();
    private final SharedPreferences prefs;
    private final Context strings;
    private volatile JSONObject session;
    private volatile ServerSocket listener;
    private volatile Socket accepted;
    private volatile boolean cancelled;
    private volatile String stage="idle";
    private String pendingClient="";
    void prepareSignIn(){AuthReturnActivity.revokeReturn();cancelled=false;}
    boolean wasCancelled(){return cancelled;}
    static String diagnostic(Exception e){if(e instanceof AuthFailure)return ((AuthFailure)e).code;if(e instanceof java.net.SocketTimeoutException)return "TIMEOUT";if(e instanceof SecurityException)return "VALIDATION";return "CONNECTION";}
    private static final class AuthFailure extends IOException {final String code;AuthFailure(String c){super(c);code=c;}}
    static final class Model {
        final String id,name;
        Model(String id,String name){this.id=id;this.name=name;}
    }
    interface Browser { void open(Uri uri); }
    ChatGptClient(Context c){
        strings=c;
        prefs=c.getApplicationContext().getSharedPreferences("chatgpt_private",Context.MODE_PRIVATE);
        try{session=load();}catch(Exception e){session=null;}
    }
    boolean signedIn(){JSONObject current=session;return current!=null&&!current.optString("access_token").isEmpty();}
    boolean permitted(){JSONObject current=session;return current!=null&&!current.optString("access_token").isEmpty()&&hasScope(current.optString("scope"));}
    String account(){JSONObject current=session;return current==null?"":current.optString("email",current.optString("subject"));}
    private static boolean hasScope(String scope){return Arrays.asList(scope.split("\\s+")).contains(SCOPE);}
    private static String b64(byte[] b){return Base64.encodeToString(b,Base64.URL_SAFE|Base64.NO_WRAP|Base64.NO_PADDING);}
    private static byte[] un64(String s){return Base64.decode(s,Base64.URL_SAFE|Base64.NO_WRAP|Base64.NO_PADDING);}
    private static String random(){byte[] b=new byte[32];RNG.nextBytes(b);return b64(b);}
    private static String enc(String s)throws Exception{return URLEncoder.encode(s,"UTF-8");}
    private static String form(String... args)throws Exception{
        StringBuilder b=new StringBuilder();for(int i=0;i<args.length;i+=2){if(i>0)b.append('&');b.append(enc(args[i])).append('=').append(enc(args[i+1]));}return b.toString();
    }
    private static String read(InputStream in,int max)throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[4096];int n;
        while((n=in.read(b))!=-1){if(out.size()+n>max)throw new IOException("Response too large");out.write(b,0,n);}return out.toString("UTF-8");
    }
    private static HttpsURLConnection connect(String url)throws Exception{
        HttpsURLConnection c=(HttpsURLConnection)new URL(url).openConnection();
        c.setInstanceFollowRedirects(false);c.setConnectTimeout(15000);c.setReadTimeout(30000);c.setUseCaches(false);
        return c;
    }
    private static JSONObject request(String url,String bearer,String body)throws Exception{
        HttpsURLConnection c=connect(url);
        try{
            if(bearer!=null)c.setRequestProperty("Authorization","Bearer "+bearer);
            if(body!=null){c.setRequestMethod("POST");c.setDoOutput(true);c.setRequestProperty("Content-Type","application/x-www-form-urlencoded");try(OutputStream out=c.getOutputStream()){out.write(body.getBytes(StandardCharsets.UTF_8));}}
            int code=c.getResponseCode();if(code!=200)throw new AuthFailure("HTTP "+code);
            try(InputStream in=c.getInputStream()){return SourcePayload.readObject(in,2*1024*1024);}
        }finally{c.disconnect();}
    }
    private javax.crypto.SecretKey key()throws Exception{
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        if(!ks.containsAlias(KEY)){
            KeyGenerator g=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
            g.init(new KeyGenParameterSpec.Builder(KEY,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build());g.generateKey();
        }
        return (javax.crypto.SecretKey)ks.getKey(KEY,null);
    }
    private JSONObject load()throws Exception{
        String value=prefs.getString("session",null);if(value==null)return null;
        String[] parts=value.split("\\.",-1);if(parts.length!=2)throw new IOException("Invalid session");
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,un64(parts[0])));
        return new JSONObject(new String(cipher.doFinal(un64(parts[1])),StandardCharsets.UTF_8));
    }
    private void save(JSONObject value)throws Exception{
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key());
        String encrypted=b64(cipher.getIV())+"."+b64(cipher.doFinal(value.toString().getBytes(StandardCharsets.UTF_8)));
        if(!prefs.edit().putString("session",encrypted).commit())throw new IOException("Storage failed");
        session=value;
    }
    private String hostId(){
        String id=prefs.getString("host",null);if(id==null){id="urn:uuid:"+UUID.randomUUID();prefs.edit().putString("host",id).apply();}return id;
    }
    void cancelSignIn(){cancelled=true;AuthReturnActivity.revokeReturn();try{if(listener!=null)listener.close();}catch(IOException ignored){}try{if(accepted!=null)accepted.close();}catch(IOException ignored){}}
    private static String line(InputStream in,int limit)throws IOException{
        ByteArrayOutputStream b=new ByteArrayOutputStream();
        while(b.size()<limit){int c=in.read();if(c<0){if(b.size()==0)throw new EOFException("Stream ended");return b.toString("UTF-8").trim();}if(c=='\n')return b.toString("UTF-8").trim();b.write(c);}
        throw new IOException("Request too large");
    }
    private void reply(Socket s,boolean ok)throws IOException{
        String message=android.text.TextUtils.htmlEncode(strings.getString(ok?R.string.ai_callback_received:R.string.ai_callback_failed));
        String link=android.text.TextUtils.htmlEncode(strings.getString(R.string.ai_return_app));
        // Never echo the callback URI, code, state, account or token in the response.
        String html="<!doctype html><html dir=\"auto\"><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width, initial-scale=1\"><title>ITSECQ</title></head><body style=\"font:18px sans-serif;padding:24px\"><h1>ITSECQ</h1><p>"+message+"</p>"
            +(ok?"<p><a style=\"display:inline-block;padding:16px;background:#083b5c;color:white;text-decoration:none;border-radius:8px\" href=\"intent://oauth-return#Intent;scheme=itsecq;package=org.itsecq.android;end\">"+link+"</a></p>":"")+"</body></html>";
        byte[] body=html.getBytes(StandardCharsets.UTF_8);
        OutputStream out=s.getOutputStream();
        out.write(("HTTP/1.1 "+(ok?"200 OK":"400 Bad Request")+"\r\nContent-Type: text/html; charset=utf-8\r\nCache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nContent-Security-Policy: default-src 'none'; style-src 'unsafe-inline'; base-uri 'none'; form-action 'none'\r\nX-Content-Type-Options: nosniff\r\nConnection: close\r\nContent-Length: "+body.length+"\r\n\r\n").getBytes(StandardCharsets.US_ASCII));out.write(body);out.flush();
    }
    private static JSONObject validateId(String jwt,String client,String nonce)throws Exception{
        String[] p=jwt.split("\\.",-1);if(p.length!=3)throw new SecurityException();
        if(jwt.length()>131072)throw new SecurityException();
        JSONObject h=SourcePayload.readObject(new ByteArrayInputStream(un64(p[0])),16384);
        if(!"RS256".equals(h.optString("alg"))||h.optString("kid").isEmpty())throw new SecurityException();
        JSONArray keys=request(AUTH+"/.well-known/jwks.json",null,null).getJSONArray("keys");
        PublicKey publicKey=null;
        for(int i=0;i<keys.length();i++){
            JSONObject k=keys.getJSONObject(i);
            if(h.getString("kid").equals(k.optString("kid"))&&"RSA".equals(k.optString("kty"))&&"RS256".equals(k.optString("alg","RS256"))){
                BigInteger n=new BigInteger(1,un64(k.getString("n"))), e=new BigInteger(1,un64(k.getString("e")));
                if(n.bitLength()<2048)throw new SecurityException();
                publicKey=KeyFactory.getInstance("RSA").generatePublic(new RSAPublicKeySpec(n,e));break;
            }
        }
        if(publicKey==null)throw new SecurityException();
        Signature sig=Signature.getInstance("SHA256withRSA");sig.initVerify(publicKey);sig.update((p[0]+"."+p[1]).getBytes(StandardCharsets.US_ASCII));
        if(!sig.verify(un64(p[2])))throw new SecurityException();
        JSONObject claims=SourcePayload.readObject(new ByteArrayInputStream(un64(p[1])),65536);
        long now=System.currentTimeMillis()/1000;
        Object aud=claims.get("aud");boolean audience=client.equals(aud);
        if(aud instanceof JSONArray){JSONArray a=(JSONArray)aud;for(int i=0;i<a.length();i++)if(client.equals(a.optString(i)))audience=true;if(a.length()>1&&!client.equals(claims.optString("azp")))audience=false;}
        if(!audience||!AUTH.equals(claims.optString("iss"))||claims.getLong("exp")<=now||claims.optLong("iat",now)>now+60||claims.optLong("nbf",0)>now+60||!nonce.equals(claims.optString("nonce"))||claims.optString("sub").isEmpty())throw new SecurityException();
        return claims;
    }
    synchronized void signIn(Browser browser)throws Exception{
        if(cancelled)throw new AuthFailure("CANCELLED");
        String previous=session==null?"":session.optString("client_id");
        String subject=session==null?"":session.optString("subject");
        String state=random(),nonce=random(),verifier=random();
        String challenge=b64(MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)));
        String redirect;Uri callback=null;
        try(ServerSocket server=new ServerSocket()){
            listener=server;server.bind(new InetSocketAddress(InetAddress.getByName("127.0.0.1"),0));server.setSoTimeout(180000);
            redirect="http://127.0.0.1:"+server.getLocalPort()+"/auth/callback";
            Uri.Builder u=Uri.parse(AUTH+"/api/accounts/authorize").buildUpon()
                .appendQueryParameter("client_id",previous.isEmpty()?"dynamic_agent_client":previous)
                .appendQueryParameter("ext_agent_host_id",hostId()).appendQueryParameter("response_type","code")
                .appendQueryParameter("redirect_uri",redirect).appendQueryParameter("scope","openid profile email offline_access resource.invoke "+SCOPE)
                .appendQueryParameter("resource",API).appendQueryParameter("state",state).appendQueryParameter("nonce",nonce)
                .appendQueryParameter("code_challenge_method","S256").appendQueryParameter("code_challenge",challenge);
            if(previous.isEmpty())u.appendQueryParameter("agent_name_hint","ITSECQ");
            if(session!=null&&!session.optString("id_token").isEmpty())u.appendQueryParameter("id_token_hint",session.optString("id_token"));
            if(session!=null&&session.optString("email").contains("@"))u.appendQueryParameter("login_hint",session.optString("email"));
            if(cancelled)throw new IOException("Cancelled");browser.open(u.build());
            long deadline=android.os.SystemClock.elapsedRealtime()+180000;
            while(!cancelled&&callback==null){
                long remaining=deadline-android.os.SystemClock.elapsedRealtime();
                if(remaining<=0)throw new AuthFailure("CALLBACK_TIMEOUT");
                server.setSoTimeout((int)remaining);
                try(Socket socket=server.accept()){
                    accepted=socket;socket.setSoTimeout((int)Math.min(5000,Math.max(1,remaining)));
                    String[] parts=line(socket.getInputStream(),16384).split(" ");
                    Uri candidate=null;
                    if(parts.length==3&&"GET".equals(parts[0])&&parts[1].startsWith("/auth/callback?")){
                        Uri test=Uri.parse("http://127.0.0.1"+parts[1]);
                        if(test.getQueryParameters("state").size()==1&&state.equals(test.getQueryParameter("state")))candidate=test;
                    }
                    if(candidate==null){try{reply(socket,false);}catch(IOException ignored){}continue;}
                    if(candidate.getQueryParameter("error")!=null){try{reply(socket,false);}catch(IOException ignored){}throw new AuthFailure("AUTH_DENIED");}
                    if(candidate.getQueryParameters("code").size()!=1||candidate.getQueryParameter("code").isEmpty()){
                        try{reply(socket,false);}catch(IOException ignored){}throw new AuthFailure("CALLBACK_INVALID");
                    }
                    callback=candidate;AuthReturnActivity.allowReturn();if(cancelled){AuthReturnActivity.revokeReturn();throw new AuthFailure("CANCELLED");}try{reply(socket,true);}catch(IOException ignored){}
                }catch(AuthFailure e){throw e;}catch(java.net.SocketTimeoutException e){
                    if(android.os.SystemClock.elapsedRealtime()>=deadline)throw new AuthFailure("CALLBACK_TIMEOUT");
                }catch(IOException e){if(cancelled)throw e;}finally{accepted=null;}
            }
        }finally{listener=null;accepted=null;}
        if(cancelled||callback==null)throw new AuthFailure("CANCELLED");
        String issued=callback.getQueryParameter("client_id");
        if(!previous.isEmpty()){if(issued!=null&&!previous.equals(issued))throw new SecurityException();issued=previous;}
        if(issued==null||!issued.startsWith("oaiapp_")||callback.getQueryParameters("client_id").size()>1)throw new SecurityException();
        pendingClient=issued;
        JSONObject tokens=request(TOKEN,null,form("grant_type","authorization_code","client_id",issued,"code",callback.getQueryParameter("code"),"code_verifier",verifier,"redirect_uri",redirect,"resource",API));
        JSONObject claims=validateId(tokens.getString("id_token"),issued,nonce);
        if(!subject.isEmpty()&&!subject.equals(claims.getString("sub")))throw new SecurityException();
        if(cancelled)throw new IOException("Cancelled");
        tokens.put("client_id",issued);tokens.put("subject",claims.getString("sub"));tokens.put("email",claims.optString("email",claims.getString("sub")));
        tokens.put("expires_at",System.currentTimeMillis()/1000+tokens.getLong("expires_in"));
        if(!"Bearer".equalsIgnoreCase(tokens.getString("token_type"))||tokens.getString("access_token").isEmpty())throw new SecurityException();
        save(tokens);pendingClient="";
    }
    private String access()throws Exception{
        if(!permitted())throw new SecurityException();
        if(session.getLong("expires_at")<=System.currentTimeMillis()/1000+60){
            String oldRefresh=session.getString("refresh_token");
            JSONObject r=request(TOKEN,null,form("grant_type","refresh_token","client_id",session.getString("client_id"),"refresh_token",oldRefresh,"resource",API));
            if(!"Bearer".equalsIgnoreCase(r.getString("token_type"))||r.getString("access_token").isEmpty()||r.getString("refresh_token").isEmpty())throw new SecurityException();
            JSONObject updated=new JSONObject(session.toString());
            updated.put("access_token",r.getString("access_token"));updated.put("refresh_token",r.getString("refresh_token"));
            updated.put("scope",r.optString("scope",session.optString("scope")));updated.put("expires_at",System.currentTimeMillis()/1000+r.getLong("expires_in"));
            // Retain original verified ID token as the reauthorization hint.
            save(updated);if(!permitted())throw new SecurityException();
        }
        return session.getString("access_token");
    }
    synchronized List<Model> models()throws Exception{
        JSONArray list=request(API+"/models",access(),null).getJSONArray("models");
        return validatedModels(list);
    }
    static List<Model> validatedModels(JSONArray list)throws Exception{
        if(list.length()>2000)throw new IOException("Model catalog limit");
        ArrayList<Model> out=new ArrayList<>();Set<String> seen=new HashSet<>();
        for(int i=0;i<list.length();i++){
            JSONObject m=list.getJSONObject(i);
            if(!"list".equals(m.opt("visibility")))continue;
            Object rawId=m.opt("slug"),rawName=m.opt("display_name");
            if(!(rawId instanceof String)||!(rawName instanceof String))throw new IOException("Invalid model metadata");
            String id=(String)rawId,name=(String)rawName;
            if(!id.matches("[A-Za-z0-9][A-Za-z0-9._:-]{0,199}")||name.trim().isEmpty()||name.length()>250
                ||Pattern.compile("[\\p{Cc}\\u202A-\\u202E\\u2066-\\u2069]").matcher(name).find())
                throw new IOException("Invalid model metadata");
            if(!seen.add(id))throw new IOException("Duplicate model identifier");
            out.add(new Model(id,name));
        }
        return out;
    }
    static Model latest(List<Model> models){
        Model best=null;int major=-1,minor=-1,variant=-1;
        Pattern p=Pattern.compile("^gpt-(\\d+)(?:\\.(\\d+))?(-[a-z0-9.-]+)?$");
        for(Model m:models){
            String id=m.id.toLowerCase(Locale.ROOT);
            Matcher match=p.matcher(id);if(!match.matches())continue;
            String suffix=match.group(3);
            // Prefer a general model over reduced variants within the same version.
            // Unknown suffixes are not assumed to be general-purpose text models.
            int rank=suffix==null?3:"-pro".equals(suffix)?4:"-mini".equals(suffix)?2:"-nano".equals(suffix)?1:0;
            if(rank==0)continue;
            try{
                int a=Integer.parseInt(match.group(1)),b=match.group(2)==null?0:Integer.parseInt(match.group(2));
                if(a>major||(a==major&&(b>minor||(b==minor&&(rank>variant||(rank==variant&&best!=null&&m.id.compareTo(best.id)<0)))))){
                    major=a;minor=b;variant=rank;best=m;
                }
            }catch(NumberFormatException ignored){}
        }
        return best; // version/name heuristic, not a capability benchmark
    }
    synchronized String suggest(String model,String prompt)throws Exception{
        String bearer=access();HttpsURLConnection c=connect(API+"/responses");
        try{
            c.setReadTimeout(90000);c.setRequestMethod("POST");c.setDoOutput(true);c.setRequestProperty("Authorization","Bearer "+bearer);c.setRequestProperty("Content-Type","application/json");c.setRequestProperty("Accept","text/event-stream");
            JSONObject body=new JSONObject().put("model",model).put("store",false).put("stream",true).put("input",new JSONArray().put(new JSONObject().put("role","user").put("content",prompt)));
            try(OutputStream out=c.getOutputStream()){out.write(body.toString().getBytes(StandardCharsets.UTF_8));}
            int code=c.getResponseCode();if(code!=200)throw new IOException("HTTP "+code);
            try(InputStream in=c.getInputStream()){return readGuidance(in);}
        }finally{c.disconnect();}
    }
    // Strict UTF-8 and terminated lines; count actual wire bytes, including whitespace.
    private static String guidanceLine(InputStream in,long[] received,long byteLimit,StreamDeadline deadline)throws IOException{
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        while(bytes.size()<262144){
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
            checkDeadline(deadline);
            int value=in.read();
            checkDeadline(deadline);
            if(value<0)throw new EOFException("Incomplete event stream");
            if(++received[0]>byteLimit)throw new IOException("Stream limit");
            if(value==10)return StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes.toByteArray())).toString().trim();
            bytes.write(value);
        }
        throw new IOException("Event line limit");
    }
    static String readGuidance(InputStream in)throws Exception{
        return readGuidance(new BufferedInputStream(in),8L*1024*1024);
    }
    static String readGuidance(InputStream in,long byteLimit)throws Exception{
        long start=android.os.SystemClock.elapsedRealtime();
        return readGuidance(in,byteLimit,()->android.os.SystemClock.elapsedRealtime()-start>=180000L);
    }
    interface StreamDeadline {boolean expired();}
    private static void checkDeadline(StreamDeadline deadline)throws IOException{
        if(deadline.expired())throw new SocketTimeoutException("Guidance stream deadline");
    }
    static String readGuidance(InputStream in,long byteLimit,StreamDeadline deadline)throws Exception{
        StringBuilder output=new StringBuilder();
        int events=0;long[] received={0};
        while(events++<50000){
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
            String row=guidanceLine(in,received,byteLimit,deadline);
            if(!row.startsWith("data:"))continue;
            String data=row.substring(5).trim();
            if("[DONE]".equals(data))break;
            JSONObject event=SourcePayload.parseObject(data,262144);String type=event.optString("type");
            if("response.output_text.delta".equals(type)){
                Object delta=event.opt("delta");
                if(!(delta instanceof String))throw new IOException("Invalid text delta");
                output.append((String)delta);
                if(output.length()>60000)throw new IOException("Output too large");
            }else if("response.completed".equals(type)){
                JSONObject response=event.optJSONObject("response");
                if(response==null||!"completed".equals(response.opt("status"))||output.toString().trim().isEmpty())
                    throw new IOException("Incomplete inference");
                return output.toString();
            }else if("error".equals(type)||"response.failed".equals(type)||"response.incomplete".equals(type)||"response.refusal.delta".equals(type)||"response.refusal.done".equals(type))
                throw new IOException("Incomplete inference");
        }
        throw new IOException("Incomplete inference");
    }
    interface RegistrationWriter {void write(JSONObject value)throws Exception;}
    interface Cleanup {void run()throws Exception;}
    void clearLocalSession(JSONObject registration,RegistrationWriter writer,Cleanup remove,Cleanup destroy)throws Exception{
        session=null;
        try{writer.write(registration);}
        catch(Exception failure){
            // Cleanup operations are independent; persistent deletion is best effort.
            try{remove.run();}catch(Exception ignored){}
            try{destroy.run();}catch(Exception ignored){}
            throw failure;
        }
    }
    synchronized boolean signOut()throws Exception{
        AuthReturnActivity.revokeReturn();
        boolean revoked=true;
        if(session!=null&&!session.optString("refresh_token").isEmpty()){
            try{
                JSONObject discovery=request(AUTH+"/.well-known/openid-configuration",null,null);
                String endpoint=discovery.getString("revocation_endpoint");Uri u=Uri.parse(endpoint);
                if(!"https".equals(u.getScheme())||!"auth.openai.com".equals(u.getHost())||u.getUserInfo()!=null||(u.getPort()!=-1&&u.getPort()!=443)||u.getFragment()!=null)throw new SecurityException();
                HttpsURLConnection c=connect(endpoint);try{c.setRequestMethod("POST");c.setDoOutput(true);c.setRequestProperty("Content-Type","application/x-www-form-urlencoded");
                    try(OutputStream out=c.getOutputStream()){out.write(form("token",session.getString("refresh_token"),"token_type_hint","refresh_token","client_id",session.getString("client_id")).getBytes(StandardCharsets.UTF_8));}
                    revoked=c.getResponseCode()==200;
                }finally{c.disconnect();}
            }catch(Exception e){revoked=false;}
        }
        if(session!=null){
            JSONObject registration=new JSONObject().put("client_id",session.getString("client_id")).put("subject",session.getString("subject")).put("email",session.optString("email"));
            // Disable local authenticated use even if writing the reduced record fails.
            clearLocalSession(registration,this::save,()->prefs.edit().remove("session").commit(),()->{
                KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);ks.deleteEntry(KEY);
            });
        }
        return revoked;
    }
}
