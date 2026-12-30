// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

import android.app.Activity;
import android.app.Instrumentation;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.pdf.PdfRenderer;
import android.os.Bundle;
import android.os.LocaleList;
import android.os.ParcelFileDescriptor;
import android.view.View;
import android.widget.ListView;
import android.widget.CheckBox;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import org.json.JSONObject;

/** Native Android smoke checks for a disposable CI installation only. */
public final class SmokeInstrumentation extends Instrumentation {
    private static final String[] LANGUAGES={"en","ca","es","fr","de","pt","it","zh","hi","ar"};
    private String stage="initialization";
    private boolean isolated,offlineChecked;
    private String phase,portable,bound;
    @Override public void onCreate(Bundle args){
        super.onCreate(args);
        isolated=args!=null&&"true".equals(args.getString("isolatedFixture"));
        if(isolated){
            phase=args.getString("installation");
            portable=args.getString("portable");
            bound=args.getString("bound");
        }
        start();
    }
    private static void require(boolean condition,String name)throws IOException{
        if(!condition)throw new IOException(name);
    }
    interface Checked {void run()throws Exception;}
    private static void rejected(Checked action)throws Exception{
        try{action.run();}catch(IOException|GeneralSecurityException expected){return;}
        throw new AssertionError("Unexpected successful operation");
    }
    @Override public void onStart(){
        Bundle result=new Bundle();
        try{
            Context ctx=getTargetContext();
            stage="isolated-fixture";
            require(isolated,"Explicit isolated fixture required");
            require((ctx.getApplicationInfo().flags&android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE)!=0,"Debug only");
            AuditVault vault=new AuditVault(ctx);

            SharedPreferences settings=ctx.getSharedPreferences("settings",Context.MODE_PRIVATE);
            require(settings.getAll().isEmpty()&&ctx.getSharedPreferences("chatgpt_private",Context.MODE_PRIVATE).getAll().isEmpty()
                &&ctx.getSharedPreferences("archive_folder",Context.MODE_PRIVATE).getAll().isEmpty(),"Fresh installation required");
            if(phase!=null){
                installationFixture(ctx,vault,result);
                finish(Activity.RESULT_OK,result);
                return;
            }
            require(vault.list().isEmpty(),"Empty fixture vault required");
            stage="localized-resources";resources(ctx);
            stage="auth-return";authReturn();
            stage="local-ai-response";localAiResponse();
            stage="chat-ai-response";chatAiResponse();
            stage="guidance-restore";guidanceRestore(ctx);
            stage="chat-ai-models";chatAiModels();
            stage="auth-storage-failure";authStorageFailure(ctx);
            stage="keystore-vault";storage(vault);
            stage="multi-slot-recovery";multiSlot(vault);
            stage="interrupted-restore";interruptedRestore(ctx,vault);
            stage="portable-recovery";portableRecovery(ctx,vault);
            stage="portable-backups";portable();
            stage="platform-json";
            require(SourcePayload.parseObject("{\"sample\":\"Català 中文 العربية\"}",512).getString("sample").contains("中文"),"JSON Unicode");
            try{SourcePayload.parseObject("{} {}",32);throw new AssertionError("Trailing data");}catch(IOException|org.json.JSONException expected){}
            if(android.os.Build.VERSION.SDK_INT>=35){
                stage="document-provider";DocumentProviderFixture.run(ctx);
                result.putString("provider","verified-truncated-revoked-retry-pass");
            }
            stage="sbom-provenance";sbomProvenance(result);
            stage="pdf-renderer";pdf(ctx);
            try{
                for(String code:new String[]{"en","ca","ar"}){
                    stage="activity-"+code;
                    require(settings.edit().putString("language",code).putBoolean("automatic_mode","ca".equals(code)).commit(),"Preferences");
                    launch(ctx,code,"ca".equals(code));
                }
                stage="demo-report";demoReportFixture(ctx,vault);
                stage="demo-profile";demoProfileFixture(ctx,vault);
                result.putString("demoProfile","education-medium-pass");
                stage="interactive-fixture";
                require(settings.edit().putString("language","en").putBoolean("automatic_mode",false).commit(),"Interactive preferences");
                interactive(ctx,vault);
                recreateWorksheet(ctx,settings);
            }finally{settings.edit().remove("language").remove("automatic_mode").commit();}
            result.putString("offline",offlineChecked?"no-default-network-pass":"network-present");
            result.putString("smoke","ITSECQ_SMOKE_PASS");
            result.putString("coverage","resources-10;activity-3;keystore;multi-slot;interrupted-restore;portable-recovery;portable;bundle;json;provider;sbom-provenance;pdf;ui-mode;scope-guard;ui-save-load;ui-reset;ui-recreate;field-accessibility");
            finish(Activity.RESULT_OK,result);
        }catch(Throwable failure){
            result.putString("smoke","ITSECQ_SMOKE_FAIL");
            result.putString("stage",stage);
            result.putString("failureType",failure.getClass().getSimpleName());
            Throwable cause=failure;
            for(int depth=0;depth<6&&cause.getCause()!=null;depth++)cause=cause.getCause();
            result.putString("rootType",cause.getClass().getSimpleName());
            int frame=0;
            for(StackTraceElement line:cause.getStackTrace())if(line.getClassName().startsWith("org.itsecq.android.")&&frame<4)
                result.putString("frame"+frame++,line.getClassName()+"."+line.getMethodName()+"@"+line.getLineNumber());
            finish(Activity.RESULT_CANCELED,result);
        }
    }
    // These phases run only on a fresh, disposable API 35 debug emulator.
    // The host carries two short encrypted synthetic records across uninstall.
    private void installationFixture(Context ctx,AuditVault vault,Bundle result)throws Exception{
        stage="installation-"+phase;
        require(android.os.Build.VERSION.SDK_INT==35,"API 35 fixture");
        String a=fixture("CI install A"),b=fixture("CI install B");
        char[] pass="CI-only-portable-installation-test".toCharArray();
        byte[] plain=null;
        try{
            if("export".equals(phase)){
                require(vault.list().isEmpty(),"Fresh export");
                String id=vault.saveNew(a);
                vault.saveNew(b);
                plain=BackupBundle.encode("{}",vault.exportAll());
                byte[] encrypted=PortableAudit.encryptPayload(plain,pass,true);
                result.putString("portable",android.util.Base64.encodeToString(encrypted,android.util.Base64.NO_WRAP));
                result.putString("bound",android.util.Base64.encodeToString(vault.encryptedCopy(id),android.util.Base64.NO_WRAP));
            }else if("import".equals(phase)){
                require(vault.list().isEmpty(),"Reinstall must clear app data");
                require(bound!=null&&portable!=null&&bound.length()<8192&&portable.length()<8192,"Fixture envelope");
                byte[] archive=android.util.Base64.decode(bound,android.util.Base64.DEFAULT);
                AuditArchiveFormat.slotId(archive);
                rejected(()->vault.recoverArchive(archive));
                plain=PortableAudit.decryptPayload(android.util.Base64.decode(portable,android.util.Base64.DEFAULT),pass,true);
                BackupBundle data=BackupBundle.decode(plain);
                require(data.audits.size()==2&&data.audits.containsAll(Arrays.asList(a,b)),"Exact imported pair");
                vault.saveMany(data.audits);
                // Interrupt a ready batch after one move. The next process must
                // finish it without duplicates or changes to the first slot.
                File root=ctx.getNoBackupFilesDir(),ready=new File(root,AuditVault.READY);
                File record=new File(root,"audit-v2-"+vault.list().get(1).id+".enc");
                require(ready.mkdir()&&record.renameTo(new File(ready,record.getName())),"Stage process restart");
            }else if("resume".equals(phase)){
                File ready=new File(ctx.getNoBackupFilesDir(),AuditVault.READY);
                require(ready.isDirectory(),"Committed batch present at restart");
                List<String> rows=vault.exportAll();
                require(rows.size()==2&&rows.containsAll(Arrays.asList(a,b))&&!ready.exists(),"Restart recovery");
                require(vault.list().size()==2,"Idempotent recovery");
                for(AuditVault.Slot row:vault.list())vault.remove(row);
                require(vault.list().isEmpty(),"Installation fixture cleanup");
            }else throw new IOException("Unknown fixture");
            result.putString("installation",phase+"-pass");
        }finally{
            Arrays.fill(pass,Character.MIN_VALUE);
            if(plain!=null)Arrays.fill(plain,(byte)0);
        }
    }

    private static void authStorageFailure(Context ctx)throws Exception{
        ChatGptClient client=new ChatGptClient(ctx);
        JSONObject registration=new JSONObject().put("client_id","synthetic-fixture");
        int[] calls={0,0,0};
        IOException failure=new IOException("Synthetic storage failure");
        try{
            client.clearLocalSession(registration,value->{calls[0]++;throw failure;},
                ()->{calls[1]++;throw new IOException("Synthetic removal failure");},
                ()->{calls[2]++;});
            throw new AssertionError("Expected local storage failure");
        }catch(IOException expected){require(expected==failure,"Original failure preserved");}
        require(Arrays.equals(calls,new int[]{1,1,1}),"Independent cleanup attempts");
        require(!client.signedIn()&&!client.permitted(),"Local authentication disabled");
        client.clearLocalSession(registration,value->{calls[0]++;},()->{calls[1]++;},()->{calls[2]++;});
        require(Arrays.equals(calls,new int[]{2,1,1}),"No cleanup after successful write");
        require(ctx.getSharedPreferences("chatgpt_private",Context.MODE_PRIVATE).getAll().isEmpty(),"No credentials stored by fixture");
    }

    private static MainActivity.GuidanceRun restorePartial(JSONObject input)throws IOException{
        return MainActivity.restoreGuidance(input,"Example","Scope","example.invalid",2);
    }
    private static void guidanceRestore(Context ctx)throws Exception{
        MainActivity.GuidanceRun source=new MainActivity.GuidanceRun(true,true,"ca","private-endpoint","private-preference",
            new String[]{"Inventari","Accés"},null,"Example","Scope","example.invalid");
        source.next=1;source.answers[0]="Primera línia\nSegona línia";source.models[0]="Model";
        source.dates[0]="2026-01-02T03:04:05Z";
        String saved=MainActivity.encodeGuidance(source).toString();
        require(!saved.contains("private-"),"Guidance excludes runtime settings");
        AuditVault storage=new AuditVault(ctx);
        int slots=storage.list().size();
        require(storage.readGuidance()==null,"Empty guidance fixture");
        MainActivity.GuidanceRun review;
        try{
            storage.saveGuidance(saved);
            AuditVault reopened=new AuditVault(ctx);
            require(reopened.list().size()==slots&&reopened.exportAll().size()==slots,"Separate recovery file");
            review=restorePartial(new JSONObject(reopened.readGuidance()));
            rejected(()->storage.saveGuidance(new String(new char[AuditVault.MAX+1])));
            require(saved.equals(reopened.readGuidance()),"Oversized write preserves saved guidance");
        }finally{storage.removeGuidance();}
        require(storage.readGuidance()==null,"Recovery copy removed");
        require(review.next==1&&review.restored&&review.stopped&&review.paused&&!review.requesting
            &&review.endpoint.isEmpty()&&review.preference.isEmpty()&&review.answers[1]==null
            &&source.answers[0].equals(review.answers[0])&&source.models[0].equals(review.models[0])
            &&source.dates[0].equals(review.dates[0]),"Partial guidance review");
        rejected(()->restorePartial(new JSONObject(saved).put("scope","Different")));
        rejected(()->restorePartial(new JSONObject(saved).put("schema","1")));
        rejected(()->restorePartial(new JSONObject(saved).put("automatic","true")));
        rejected(()->restorePartial(new JSONObject(saved).put("rows",new org.json.JSONArray())));
        JSONObject wrongTitle=new JSONObject(saved);
        wrongTitle.getJSONArray("titles").put(1,JSONObject.NULL);
        rejected(()->restorePartial(wrongTitle));
        for(Object[] change:new Object[][]{{"index",0.5},{"index","0"},{"answer",42},{"answer",JSONObject.NULL},
                {"model",false},{"utc","invalid"}}){
            JSONObject malformed=new JSONObject(saved);
            malformed.getJSONArray("rows").getJSONObject(0).put((String)change[0],change[1]);
            rejected(()->restorePartial(malformed));
        }
        JSONObject duplicate=new JSONObject(saved);
        org.json.JSONArray rows=duplicate.getJSONArray("rows");
        rows.put(new JSONObject(rows.getJSONObject(0).toString()));
        rejected(()->restorePartial(duplicate));
        rows.getJSONObject(1).put("index",1);
        require(restorePartial(duplicate).next==2,"Complete guidance review");
    }
    private static String chatStream(String data)throws Exception{
        return ChatGptClient.readGuidance(new ByteArrayInputStream(data.getBytes(StandardCharsets.UTF_8)));
    }
    private static void chatAiModels()throws Exception{
        List<ChatGptClient.Model> candidates=Arrays.asList(
            new ChatGptClient.Model("gpt-6.2-mini","Mini"),
            new ChatGptClient.Model("gpt-6.2","General"),
            new ChatGptClient.Model("gpt-6.2-pro","Pro"),
            new ChatGptClient.Model("gpt-99-image","Image"),
            new ChatGptClient.Model("gpt-99-unknown","Unknown"),
            new ChatGptClient.Model("gpt-5.9","Older"));
        require("gpt-6.2-pro".equals(ChatGptClient.latest(candidates).id),"Version and variant selection");
        Collections.reverse(candidates);
        require("gpt-6.2-pro".equals(ChatGptClient.latest(candidates).id),"Catalog order independent");
        require(ChatGptClient.latest(Collections.singletonList(new ChatGptClient.Model("gpt-99-unknown","Unknown")))==null,"Unknown automatic variant excluded");

        JSONObject valid=new JSONObject().put("visibility","list").put("slug","gpt-6.2").put("display_name","Synthetic model");
        org.json.JSONArray catalog=new org.json.JSONArray().put(valid);
        require(ChatGptClient.validatedModels(catalog).size()==1,"Valid catalog");
        rejected(()->ChatGptClient.validatedModels(new org.json.JSONArray().put(valid).put(valid)));
        rejected(()->ChatGptClient.validatedModels(new org.json.JSONArray().put(new JSONObject(valid.toString()).put("slug","bad model"))));
        rejected(()->ChatGptClient.validatedModels(new org.json.JSONArray().put(new JSONObject(valid.toString()).put("slug",123))));
        rejected(()->ChatGptClient.validatedModels(new org.json.JSONArray().put(new JSONObject(valid.toString()).put("display_name","bad\nname"))));
        require(ChatGptClient.validatedModels(new org.json.JSONArray().put(new JSONObject(valid.toString()).put("visibility","hidden"))).isEmpty(),"Hidden model excluded");
    }

    private static void chatAiResponse()throws Exception{
        String delta="data: {\"type\":\"response.output_text.delta\",\"delta\":\"Generic guidance\"}\n\n";
        String done="data: {\"type\":\"response.completed\",\"response\":{\"status\":\"completed\"}}\n\n";
        require("Generic guidance".equals(chatStream(delta+done)),"Completed ChatGPT stream");
        byte[] wire=("   \n"+delta+done).getBytes(StandardCharsets.UTF_8);
        int[] checks={0};
        try{
            ChatGptClient.readGuidance(new ByteArrayInputStream(wire),wire.length,()->++checks[0]>12);
            throw new AssertionError("Expected stream deadline");
        }catch(java.net.SocketTimeoutException expected){require(checks[0]==13,"Deadline checked during reading");}
        int consumed=wire.length-1; // terminal data line ends before the final blank line
        require("Generic guidance".equals(ChatGptClient.readGuidance(new ByteArrayInputStream(wire),consumed)),"Exact stream byte limit");
        rejected(()->ChatGptClient.readGuidance(new ByteArrayInputStream(wire),consumed-1));
        Thread.currentThread().interrupt();
        try{
            try{chatStream(delta+done);throw new AssertionError("Expected interruption");}
            catch(InterruptedIOException expected){require(Thread.currentThread().isInterrupted(),"Interrupt preserved");}
        }finally{Thread.interrupted();}

        rejected(()->chatStream(delta));
        rejected(()->chatStream(delta+done.trim()));
        byte[] malformed={(byte)0xc3,(byte)0x28,10};
        rejected(()->ChatGptClient.readGuidance(new ByteArrayInputStream(malformed)));
        rejected(()->chatStream(String.join("",Collections.nCopies(262144," "))+ "\n"+delta+done));

        rejected(()->chatStream(delta+"data: [DONE]\n\n"));
        rejected(()->chatStream(done));
        rejected(()->chatStream(delta+"data: {\"type\":\"response.completed\",\"response\":{\"status\":\"incomplete\"}}\n\n"));
        rejected(()->chatStream(delta+"data: {\"type\":\"response.incomplete\"}\n\n"));
        rejected(()->chatStream("data: {\"type\":\"response.output_text.delta\",\"delta\":123}\n\n"+done));
        rejected(()->chatStream(delta+"data: {\"type\":\"response.refusal.delta\",\"delta\":\"refusal\"}\n\n"+done));
    }

    private static void localAiResponse()throws Exception{
        String model="olmo2:7b";
        JSONObject valid=new JSONObject().put("done",true).put("model",model).put("response"," Generic guidance ").put("done_reason","stop");
        require("Generic guidance".equals(LocalAi.validatedOutput(valid,model)),"Valid local response");
        for(String reason:new String[]{"length","error"}){
            JSONObject partial=new JSONObject(valid.toString()).put("done_reason",reason);
            rejected(()->LocalAi.validatedOutput(partial,model));
        }
        rejected(()->LocalAi.validatedOutput(new JSONObject(valid.toString()).put("done","true"),model));
        rejected(()->LocalAi.validatedOutput(new JSONObject(valid.toString()).put("response",123),model));
        rejected(()->LocalAi.validatedOutput(new JSONObject(valid.toString()).put("response"," "),model));
        rejected(()->LocalAi.validatedOutput(new JSONObject(valid.toString()).put("model","other"),model));
        rejected(()->LocalAi.validatedOutput(new JSONObject(valid.toString()).put("response",String.join("",Collections.nCopies(24001,"x"))),model));
    }

    private static void authReturn()throws Exception{
        AuthReturnActivity.revokeReturn();
        try{
            require(!AuthReturnActivity.takeReturn(),"Return denied without permission");
            AuthReturnActivity.allowReturn();
            require(AuthReturnActivity.takeReturn(),"Authorized UI return");
            require(!AuthReturnActivity.takeReturn(),"Return permission single use");
            AuthReturnActivity.allowReturn();
            AuthReturnActivity.revokeReturn();
            require(!AuthReturnActivity.takeReturn(),"Revoked return denied");
            AuthReturnActivity.allowReturn();
            AuthReturnActivity.revokeReturn();
            AuthReturnActivity.allowReturn();
            require(AuthReturnActivity.takeReturn(),"New return after revocation");
            require(!AuthReturnActivity.takeReturn(),"New permission single use");
            AuthReturnActivity.allowReturn();
            require(!AuthReturnActivity.takeReturnAt(Long.MAX_VALUE),"Expired return denied");
            require(!AuthReturnActivity.takeReturn(),"Expired grant cannot be reused");
            AuthReturnActivity.allowReturn();
            require(AuthReturnActivity.takeReturn(),"Fresh grant after expiry");
        }finally{AuthReturnActivity.revokeReturn();}
    }

    private static void resources(Context ctx)throws Exception{
        Set<String> settingsLabels=new HashSet<>();
        for(String code:LANGUAGES){
            Locale locale=Locale.forLanguageTag("zh".equals(code)?"zh-Hans":code);
            Configuration config=new Configuration(ctx.getResources().getConfiguration());
            config.setLocales(new LocaleList(locale));config.setLayoutDirection(locale);
            Context localized=ctx.createConfigurationContext(config);
            require(code.equals(localized.getResources().getConfiguration().getLocales().get(0).getLanguage()),"Locale");
            require(localized.getResources().getStringArray(R.array.field_help_texts).length>0,"Field help");
            String[] modules=localized.getResources().getStringArray(R.array.guide_modules);
            require(AuditGuides.ASSETS.length==localized.getResources().getStringArray(R.array.asset_categories).length,"Asset guides");
            require(AuditGuides.CONTROLS.length==localized.getResources().getStringArray(R.array.controls).length,"Control guides");
            require(AuditGuides.URLS.length==AuditGuides.LABELS.length,"Manual labels");
            java.util.Set<String> manuals=new java.util.HashSet<>();
            for(int[][] group:new int[][][]{AuditGuides.ASSETS,AuditGuides.CONTROLS})for(int[] entry:group){
                java.util.Set<Integer> sections=new java.util.HashSet<>();
                require(entry.length>1&&!modules[entry[0]].trim().isEmpty(),"Guide module");
                for(int i=1;i<entry.length;i++){
                    int id=entry[i];
                    sections.add(AuditGuides.section(id));
                    manuals.add(AuditGuides.URLS[id]);
                    require(AuditGuides.URLS[id].startsWith("https://")&&!AuditGuides.LABELS[id].isEmpty(),"Guide references");
                }
                require(sections.contains(R.string.guide_wiki)&&sections.contains(R.string.guide_vendor)
                        &&sections.contains(R.string.guide_technical),"All three guide sections per topic");
            }
            require(manuals.size()==AuditGuides.URLS.length,"Unique reachable references");
            for(int key:new int[]{R.string.guide_wiki,R.string.guide_vendor,R.string.guide_technical,R.string.guide_firefox,R.string.guide_translate,R.string.guide_fallback,R.string.settings,R.string.audit_mode,R.string.vault_save,R.string.bundle_export,R.string.feed_offline,R.string.evolution_title})
                require(!localized.getString(key).trim().isEmpty(),"Resource");
            settingsLabels.add(localized.getString(R.string.settings));
        }
        require(settingsLabels.size()>=7,"Localization coverage");
    }
    private static void sbomProvenance(Bundle result)throws Exception{
        String json="{\"bomFormat\":\"CycloneDX\",\"specVersion\":\"1.6\",\"version\":1,\"components\":["
            +"{\"type\":\"library\",\"name\":\"public-example\",\"version\":\"1.2.3\",\"purl\":\"pkg:npm/public-example@1.2.3\"},"
            +"{\"type\":\"library\",\"name\":\"private-example\",\"version\":\"1.2.3\"},"
            +"{\"type\":\"library\",\"name\":\"public-example\",\"version\":\"1.2.3\",\"purl\":\"pkg:npm/public-example@1.2.3\"}]}";
        byte[] bytes=json.getBytes(StandardCharsets.UTF_8);
        SbomImport.Batch batch=SbomImport.parse(new ByteArrayInputStream(bytes));
        require(batch.total==3&&batch.rows.size()==3&&batch.skipped==0&&batch.unmapped==1,"SBOM counts");
        require(batch.rows.get(0).index==0&&batch.rows.get(1).index==1&&batch.rows.get(2).index==2,"SBOM indices");
        require(batch.rows.get(0).mapping!=null&&batch.rows.get(2).mapping!=null
            &&batch.rows.get(1).mapping==null,"SBOM private mapping");
        StringBuilder hash=new StringBuilder();
        for(byte b:MessageDigest.getInstance("SHA-256").digest(bytes))hash.append(String.format(Locale.ROOT,"%02x",b&255));
        require(hash.toString().equals(batch.hash),"SBOM hash provenance");
        for(String invalid:new String[]{
            "{\"bomFormat\":\"CycloneDX\",\"specVersion\":\"1.6\",\"components\":[],\"components\":[]}",
            "{\"bomFormat\":\"CycloneDX\",\"specVersion\":\"1.6\",\"components\":[],\"meta\":{\"x\":1,\"\\u0078\":2}}",
            "{\"bomFormat\":\"CycloneDX\",\"specVersion\":\"1.6\",\"components\":[],}",
            "{bomFormat:\"CycloneDX\",\"specVersion\":\"1.6\",\"components\":[]}",
            "{\"bomFormat\":\"CycloneDX\",\"specVersion\":\"1.6\",\"components\":[],\"n\":01}",
            "{\"bomFormat\":\"CycloneDX\",\"specVersion\":\"1.6\",\"components\":[],\"n\":NaN}"
        })rejected(()->SbomImport.parse(new ByteArrayInputStream(invalid.getBytes(StandardCharsets.UTF_8))));
        String valid="{\"bomFormat\":\"CycloneDX\",\"specVersion\":\"1.6\",\"components\":[],\"meta\":{\"n\":-1.25e+2,\"ok\":true,\"none\":null,\"escaped\":\"a\\\"b\"}}";
        require(SbomImport.parse(new ByteArrayInputStream(valid.getBytes(StandardCharsets.UTF_8))).total==0,"Strict valid JSON");
        rejected(()->SbomImport.parse(new InputStream(){
            @Override public int read(){return 0;}
            @Override public int read(byte[] b,int off,int len){return 0;}
        }));
        byte[] oversized=new byte[SbomImport.MAX_BYTES+1];
        rejected(()->SbomImport.parse(new ByteArrayInputStream(oversized)));
        rejected(()->SbomImport.parse(new ByteArrayInputStream(new byte[]{(byte)0xc3,0x28})));
        org.json.JSONArray tooMany=new org.json.JSONArray();
        for(int i=0;i<=SbomImport.MAX_COMPONENTS;i++)tooMany.put(new JSONObject().put("type","library").put("name","sample"));
        String excess=new JSONObject().put("bomFormat","CycloneDX").put("specVersion","1.6").put("components",tooMany).toString();
        rejected(()->SbomImport.parse(new ByteArrayInputStream(excess.getBytes(StandardCharsets.UTF_8))));
        String deep="{\"bomFormat\":\"CycloneDX\",\"specVersion\":\"1.6\",\"components\":[],\"nested\":";
        StringBuilder nested=new StringBuilder(deep);
        for(int i=0;i<42;i++)nested.append('[');
        nested.append('0');
        for(int i=0;i<42;i++)nested.append(']');
        nested.append('}');
        rejected(()->SbomImport.parse(new ByteArrayInputStream(nested.toString().getBytes(StandardCharsets.UTF_8))));
        try{
            Thread.currentThread().interrupt();
            rejected(()->SbomImport.parse(new ByteArrayInputStream(bytes)));
        }finally{Thread.interrupted();}
        rejected(()->SbomImport.parse(new InputStream(){
            int reads;
            @Override public int read()throws IOException{throw new IOException("Synthetic read failure");}
            @Override public int read(byte[] b,int off,int len)throws IOException{
                if(reads++>0)throw new IOException("Synthetic read failure");
                int size=Math.min(len,bytes.length/2);
                System.arraycopy(bytes,0,b,off,size);return size;
            }
        }));
        result.putString("sbom","hash-index-private-pass");
    }
    private static String fixture(String name)throws Exception{
        return new JSONObject().put("schema",1).put("company","Synthetic CI company")
            .put("scope","Synthetic offline scope").put("domain","example.invalid")
            .put("auditName",name).put("savedUtc","2026-01-01T00:00:00Z").put("note","Fixture marker català").toString();
    }
    private static AuditVault.Slot slot(AuditVault vault,String id)throws Exception{
        for(AuditVault.Slot row:vault.list())if(id.equals(row.id)){require(row.readable,"Readable slot");return row;}
        throw new IOException("Missing slot");
    }
    private static void storage(AuditVault vault)throws Exception{
        String json=fixture("CI original"),id=vault.saveNew(json);
        try{
            AuditVault.Slot first=slot(vault,id);
            require(json.equals(vault.read(first)),"Vault round trip");
            byte[] encrypted=vault.encryptedCopy(id);
            require(!new String(encrypted,StandardCharsets.ISO_8859_1).contains("Synthetic CI company"),"Plaintext marker");
            require(json.equals(vault.recoverArchive(encrypted)),"Keystore archive recovery");
            byte[] altered=encrypted.clone();altered[altered.length-1]^=1;
            rejected(()->vault.recoverArchive(altered));
            rejected(()->vault.replace(first,fixture("Different name")));
            String copy=vault.saveNew(vault.recoverArchive(encrypted));
            require(!copy.equals(id)&&json.equals(vault.read(slot(vault,copy))),"New independent slot");
            vault.remove(first);
            rejected(()->vault.recoverArchive(encrypted));
            require(json.equals(vault.read(slot(vault,copy))),"Independent key");
        }finally{
            // The vault was verified empty before any synthetic data was created.
            for(AuditVault.Slot row:vault.list())vault.remove(row);
        }
        require(vault.list().isEmpty(),"Fixture cleanup");
    }
    private static void multiSlot(AuditVault vault)throws Exception{
        require(vault.list().isEmpty(),"Empty fixture vault");
        String baseline=fixture("CI existing"),id=vault.saveNew(baseline);
        try{
            String a=fixture("CI imported A"),b=fixture("CI imported B");
            AuditVault.RestorePlan plan=vault.planRestore(Arrays.asList(baseline,a,a,b,baseline));
            require(Arrays.equals(plan.include,new boolean[]{false,true,false,true,false}),"Existing and repeated entries");
            require(plan.room==AuditVault.MAX_SLOTS-1&&plan.unreadable==0,"Restore capacity");
            vault.saveUnique(Arrays.asList(a,b));
            require(vault.list().size()==3,"Additive restore");
            require(Arrays.equals(vault.planRestore(Arrays.asList(a,b)).include,new boolean[]{false,false}),"Repeated import");
            boolean rejected=false;
            try{vault.saveUnique(Arrays.asList(fixture("CI fresh"),b));}catch(IOException expected){rejected=true;}
            require(rejected&&vault.list().size()==3,"Recheck before writing");
            require(vault.exportAll().containsAll(Arrays.asList(baseline,a,b)),"Export all");
            require(baseline.equals(vault.read(slot(vault,id))),"Existing slot unchanged");
            // First item can be written, second exceeds the slot limit. Ordinary
            // exceptions must remove only the newly created slots.
            char[] chars=new char[AuditVault.MAX+1];Arrays.fill(chars,'x');
            rejected(()->vault.saveMany(Arrays.asList(fixture("CI rollback"),new String(chars))));
            Arrays.fill(chars,'\0');
            require(vault.list().size()==3,"Rollback new slots");
            require(vault.exportAll().containsAll(Arrays.asList(baseline,a,b)),"Rollback retained original slots");
            rejected(()->vault.saveMany(Collections.nCopies(AuditVault.MAX_SLOTS,fixture("CI capacity"))));
            require(vault.list().size()==3,"Capacity precheck");
        }finally{
            for(AuditVault.Slot row:vault.list())vault.remove(row);
        }
        require(vault.list().isEmpty(),"Fixture cleanup");
    }
    private static void interruptedRestore(Context ctx,AuditVault vault)throws Exception{
        require(vault.list().isEmpty(),"Empty recovery fixture");
        File root=ctx.getNoBackupFilesDir();
        File pending=new File(root,AuditVault.PENDING),ready=new File(root,AuditVault.READY);
        String original=fixture("CI existing"),first=fixture("CI staged A"),second=fixture("CI staged B");
        String base=vault.saveNew(original);
        try{
            String abandoned=vault.saveNew(first);
            byte[] abandonedCopy=vault.encryptedCopy(abandoned);
            File staged=new File(root,"audit-v2-"+abandoned+".enc");
            require(pending.mkdir()&&staged.renameTo(new File(pending,staged.getName())),"Stage interrupted write");
            require(new File(pending,staged.getName()+".reserved").createNewFile(),"Interrupted reservation");
            AuditVault reopened=new AuditVault(ctx);
            require(reopened.list().size()==1&&!pending.exists(),"Discard uncommitted batch");
            rejected(()->reopened.recoverArchive(abandonedCopy));
            require(original.equals(reopened.read(slot(reopened,base))),"Preserve prior slot");

            // Model a committed batch interrupted after its first move.
            reopened.saveNew(first);
            String remaining=reopened.saveNew(second);
            File last=new File(root,"audit-v2-"+remaining+".enc");
            require(ready.mkdir()&&last.renameTo(new File(ready,last.getName())),"Stage committed batch");
            AuditVault resumed=new AuditVault(ctx);
            require(resumed.exportAll().containsAll(Arrays.asList(original,first,second))&&!ready.exists(),"Complete committed batch");
            require(resumed.list().size()==3&&resumed.exportAll().size()==3,"No duplicate recovery");

            // A stale destination must never replace a saved audit or destroy its key.
            File existing=new File(root,"audit-v2-"+base+".enc");
            File collision=new File(ready,existing.getName());
            require(ready.mkdir()&&collision.createNewFile(),"Collision fixture");
            rejected(()->resumed.list());
            require(collision.delete(),"Remove synthetic collision");
            require(resumed.list().size()==3&&original.equals(resumed.read(slot(resumed,base))),"Collision preserved original");
        }finally{
            for(AuditVault.Slot row:vault.list())vault.remove(row);
        }
    }

    private static void portableRecovery(Context ctx,AuditVault vault)throws Exception{
        require(vault.list().isEmpty(),"Empty portable fixture");
        char[] password="synthetic-only-recovery-passphrase".toCharArray();
        byte[] plain=null,recovered=null;
        try{
            String a=fixture("CI català"),b=fixture("CI العربية");
            String oldId=vault.saveNew(a);
            vault.saveNew(b);
            byte[] bound=vault.encryptedCopy(oldId);
            plain=BackupBundle.encode("{}",vault.exportAll());
            byte[] portable=PortableAudit.encryptPayload(plain,password,true);
            for(AuditVault.Slot row:vault.list())vault.remove(row);
            AuditVault fresh=new AuditVault(ctx);
            rejected(()->fresh.recoverArchive(bound));
            recovered=PortableAudit.decryptPayload(portable,password,true);
            fresh.saveMany(BackupBundle.decode(recovered).audits);
            require(fresh.list().size()==2&&fresh.exportAll().containsAll(Arrays.asList(a,b)),"Portable restore after key deletion");
            String baseline=fixture("CI existing before second restore");
            String baselineId=fresh.saveNew(baseline);
            byte[] damaged=portable.clone();damaged[damaged.length-1]^=1;
            rejected(()->PortableAudit.decryptPayload(damaged,password,true));
            require(fresh.list().size()==3&&baseline.equals(fresh.read(slot(fresh,baselineId))),"Failed portable recovery preserves existing audits");
            require(fresh.exportAll().containsAll(Arrays.asList(a,b,baseline)),"Recovered data remains intact");
            rejected(()->fresh.recoverArchive(bound));
        }finally{
            Arrays.fill(password,Character.MIN_VALUE);
            if(plain!=null)Arrays.fill(plain,(byte)0);
            if(recovered!=null)Arrays.fill(recovered,(byte)0);
            for(AuditVault.Slot row:vault.list())vault.remove(row);
        }
    }

    private static void portable()throws Exception{
        String json=fixture("CI portable");
        char[] pass="fixture-only-random-style-password".toCharArray(),wrong="fixture-only-wrong-password".toCharArray();
        byte[] plain=null,recovered=null;
        try{
            byte[] encrypted=PortableAudit.encrypt(json,pass);
            require(json.equals(PortableAudit.decrypt(encrypted,pass)),"Portable round trip");
            rejected(()->PortableAudit.decrypt(encrypted,wrong));
            byte[] tampered=encrypted.clone();tampered[tampered.length-1]^=1;
            rejected(()->PortableAudit.decrypt(tampered,pass));
            plain=BackupBundle.encode("{\"language\":\"ca\"}",Arrays.asList(json,fixture("CI second")));
            byte[] bundle=PortableAudit.encryptPayload(plain,pass,true);
            recovered=PortableAudit.decryptPayload(bundle,pass,true);
            require(BackupBundle.decode(recovered).audits.size()==2,"Bundle round trip");
            rejected(()->PortableAudit.decryptPayload(bundle,wrong,true));
            byte[] corruptedBundle=bundle.clone();corruptedBundle[corruptedBundle.length-1]^=1;
            rejected(()->PortableAudit.decryptPayload(corruptedBundle,pass,true));
            byte[] truncatedBundle=Arrays.copyOf(bundle,bundle.length-1);
            rejected(()->PortableAudit.decryptPayload(truncatedBundle,pass,true));
            require(BackupBundle.decode(recovered).audits.contains(json),"Original decrypted data unchanged");
            rejected(()->PortableAudit.decrypt(bundle,pass));
        }finally{
            Arrays.fill(pass,'\0');Arrays.fill(wrong,'\0');
            if(plain!=null)Arrays.fill(plain,(byte)0);
            if(recovered!=null)Arrays.fill(recovered,(byte)0);
        }
    }
    private static void pdf(Context ctx)throws Exception{
        byte[] bytes=AuditPdf.render(null,"ITSECQ fixture","Fixture chart",
            "Synthetic data only\nCatalà 中文 العربية",new String[]{"Fixture"},new int[]{2},false);
        File file=File.createTempFile("smoke-", ".pdf",ctx.getCacheDir());
        try{
            try(FileOutputStream out=new FileOutputStream(file)){out.write(bytes);}
            ParcelFileDescriptor fd=ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY);
            try(PdfRenderer renderer=new PdfRenderer(fd)){
                require(renderer.getPageCount()>0,"PDF page count");
                try(PdfRenderer.Page page=renderer.openPage(0)){
                    require(page.getWidth()>0&&page.getHeight()>0,"PDF dimensions");
                }
            }
        }finally{if(!file.delete())throw new IOException("Fixture cleanup");}
    }
    private static int guideButtons(View view){
        int count=view instanceof Button&&"📖".contentEquals(((Button)view).getText())?1:0;
        if(view instanceof ViewGroup group)for(int i=0;i<group.getChildCount();i++)count+=guideButtons(group.getChildAt(i));
        return count;
    }
    private static Button button(View view,String text){
        if(view instanceof Button&&text.contentEquals(((Button)view).getText()))return (Button)view;
        if(view instanceof ViewGroup){
            ViewGroup group=(ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++){Button found=button(group.getChildAt(i),text);if(found!=null)return found;}
        }
        return null;
    }
    private static int checkedFields(View view){
        int count=0;
        if(view instanceof EditText){
            if(view.isSaveEnabled()||view.getImportantForAutofill()!=View.IMPORTANT_FOR_AUTOFILL_NO)
                throw new AssertionError("Sensitive field settings");
            count++;
        }
        if(view instanceof ViewGroup){ViewGroup group=(ViewGroup)view;for(int i=0;i<group.getChildCount();i++)count+=checkedFields(group.getChildAt(i));}
        return count;
    }

    private void mainCheck(Checked action)throws Exception{
        AtomicReference<Throwable> error=new AtomicReference<>();
        runOnMainSync(()->{try{action.run();}catch(Throwable failure){error.set(failure);}});
        if(error.get()!=null)throw new AssertionError("Interactive view check",error.get());
        waitForIdleSync();
    }
    private static EditText field(View view,String hint){
        if(view instanceof EditText&&hint.contentEquals(((EditText)view).getHint()==null?"":((EditText)view).getHint()))return (EditText)view;
        if(view instanceof ViewGroup){
            ViewGroup group=(ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++){EditText found=field(group.getChildAt(i),hint);if(found!=null)return found;}
        }
        return null;
    }
    private static CheckBox checkbox(View view,String text){
        if(view instanceof CheckBox&&text.contentEquals(((CheckBox)view).getText()))return (CheckBox)view;
        if(view instanceof ViewGroup){
            ViewGroup group=(ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++){CheckBox found=checkbox(group.getChildAt(i),text);if(found!=null)return found;}
        }
        return null;
    }
    private static View content(Activity a){return a.findViewById(android.R.id.content);}
    private static EditText requiredField(Activity a,int id)throws Exception{
        EditText f=field(content(a),a.getString(id));require(f!=null,"Missing worksheet field");return f;
    }
    private static CheckBox requiredCheck(Activity a,int id)throws Exception{
        CheckBox c=checkbox(content(a),a.getString(id));require(c!=null,"Missing authorization control");return c;
    }
    private void press(Activity a,String label)throws Exception{
        mainCheck(()->{
            Button b=button(content(a),label);
            require(b!=null&&b.isEnabled()&&b.getVisibility()==View.VISIBLE,"Available action");
            require(b.performClick(),"Action listener");
        });
    }
    private String modeLabel(Activity a,boolean auto){
        return a.getString(R.string.audit_mode)+": "+a.getString(auto?R.string.guidance_auto:R.string.guidance_manual);
    }
    private void verifyMode(Activity a,boolean auto)throws Exception{
        mainCheck(()->{
            require(button(content(a),modeLabel(a,auto))!=null,"Mode label");
            Button b=button(content(a),a.getString(R.string.auto_start));
            require(b!=null&&b.getVisibility()==(auto?View.VISIBLE:View.GONE),"Mode start visibility");
            require(a.getSharedPreferences("settings",Context.MODE_PRIVATE).getBoolean("automatic_mode",false)==auto,"Mode persisted");
        });
    }
    private void dialogNode(Activity activity,String label,boolean prefix,boolean click)throws Exception{
        long deadline=android.os.SystemClock.elapsedRealtime()+12000;
        while(android.os.SystemClock.elapsedRealtime()<deadline){
            java.util.concurrent.atomic.AtomicBoolean matched=new java.util.concurrent.atomic.AtomicBoolean();
            mainCheck(()->{
                AlertDialog dialog=((MainActivity)activity).currentWorksheetDialog();
                if(dialog==null||!dialog.isShowing())return;
                if(!click){
                    android.widget.TextView message=dialog.findViewById(android.R.id.message);
                    if(message==null||!message.isShown())return;
                    String text=message.getText().toString();
                    matched.set(prefix?text.startsWith(label):text.equals(label));
                    return;
                }
                ListView list=dialog.getListView();
                if(list!=null&&list.isShown()){
                    for(int i=0;i<list.getChildCount();i++){
                        int position=list.getFirstVisiblePosition()+i;
                        String text=String.valueOf(list.getItemAtPosition(position));
                        if(!(prefix?text.startsWith(label):text.equals(label)))continue;
                        View row=list.getChildAt(i);
                        if(row.isShown()&&row.isEnabled()&&list.getAdapter().isEnabled(position)){
                            matched.set(list.performItemClick(row,position,list.getItemIdAtPosition(position)));
                        }
                        return;
                    }
                }
                Button target=button(dialog.getWindow().getDecorView(),label);
                if(target!=null&&target.isShown()&&target.isEnabled())matched.set(target.performClick());
            });
            if(matched.get())return;
            android.os.SystemClock.sleep(100);
        }
        throw new IOException("Expected dialog interaction unavailable");
    }
    private void interactive(Context ctx,AuditVault vault)throws Exception{
        require(vault.list().isEmpty(),"Empty interactive fixture");
        Intent intent=new Intent(Intent.ACTION_MAIN).setClass(ctx,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        Activity a=startActivitySync(intent);
        try{
            waitForIdleSync();
            stage="ui-mode-auto";
            verifyMode(a,false);
            press(a,modeLabel(a,false));
            dialogNode(a,a.getString(R.string.guidance_auto),false,true);
            verifyMode(a,true);
            stage="ui-unauthorized-start";
            press(a,a.getString(R.string.auto_start));
            dialogNode(a,a.getString(R.string.corr_scope),false,false);
            dialogNode(a,a.getString(android.R.string.ok),false,true);
            require(vault.list().isEmpty(),"No unauthorized saved audit");
            stage="ui-mode-manual";
            press(a,modeLabel(a,true));
            dialogNode(a,a.getString(R.string.guidance_manual),false,true);
            verifyMode(a,false);
            stage="ui-synthetic-fields";
            final String company="CI synthetic interactive",scope="CI test scope",domain="example.invalid";
            mainCheck(()->{
                requiredField(a,R.string.company).setText(company);
            });
            stage="ui-demo-picker";
            press(a,a.getString(R.string.demo_load));
            mainCheck(()->{
                View root=((MainActivity)a).currentWorksheetDialog().getWindow().getDecorView();
                android.widget.Spinner sector=root.findViewWithTag("demo-sector");
                android.widget.Spinner size=root.findViewWithTag("demo-size");
                sector.setSelection(4);size.setSelection(2);
            });
            // Spinner selection listeners can run on the next layout pass.
            java.util.concurrent.atomic.AtomicBoolean ready=new java.util.concurrent.atomic.AtomicBoolean();
            for(int n=0;n<100;n++){
                runOnMainSync(()->{
                    View root=((MainActivity)a).currentWorksheetDialog().getWindow().getDecorView();
                    ready.set(containsText(root,"Luma Campus")&&containsText(root,a.getString(R.string.demo_scale,4,160)));
                });
                if(ready.get())break;
                android.os.SystemClock.sleep(50);
            }
            require(ready.get(),"Updated medium education preview");
            mainCheck(()->{
                MainActivity screen=(MainActivity)a;
                View root=screen.currentWorksheetDialog().getWindow().getDecorView();
                checkEducationPreview(a,root);
                require(button(root,a.getString(R.string.demo_compare)).performClick(),"Compare without loading");
                AlertDialog comparison=screen.currentWorksheetDialog();
                require(containsText(comparison.getWindow().getDecorView(),a.getString(R.string.demo_proposed)),"Proposal");
                comparison.cancel();
            });
            mainCheck(()->{
                MainActivity screen=(MainActivity)a;
                AlertDialog picker=screen.currentWorksheetDialog();
                require(picker.isShowing(),"Return to picker");
                View root=picker.getWindow().getDecorView();
                android.widget.Spinner sector=root.findViewWithTag("demo-sector");
                android.widget.Spinner size=root.findViewWithTag("demo-size");
                require(sector.getSelectedItemPosition()==4&&size.getSelectedItemPosition()==2,"Keep candidate");
                require(screen.sizeSelector().getSelectedItemPosition()==0&&screen.sectorSelector().getSelectedItemPosition()==0
                    &&company.contentEquals(requiredField(a,R.string.company).getText()),"Keep real worksheet");
                picker.cancel();
            });
            mainCheck(()->{
                stage="ui-demo-profile-transfer";
                MainActivity screen=(MainActivity)a;
                Intent selected=new Intent().putExtra("demoSector","education").putExtra("demoSize","small")
                    .putExtra("company","Ignore demo identity");
                int oldSize=screen.sizeSelector().getSelectedItemPosition();
                int oldSector=screen.sectorSelector().getSelectedItemPosition();
                screen.onActivityResult(MainActivity.DEMO_PROFILE,Activity.RESULT_OK,selected);
                AlertDialog confirm=screen.currentWorksheetDialog();
                require(confirm.isShowing(),"Profile transfer requires confirmation");
                View comparison=confirm.getWindow().getDecorView();
                String hiddenAsset=a.getResources().getStringArray(R.array.asset_categories)[5];
                String hiddenControl=a.getResources().getStringArray(R.array.controls)[3];
                require(containsText(comparison,a.getString(R.string.demo_hide))
                    &&containsText(comparison,"• "+hiddenAsset)&&containsText(comparison,"• 4. "+hiddenControl),
                    "Preview names hidden inventory and numbered controls");
                EditText query=comparison.findViewWithTag("report-search");
                android.widget.TextView body=comparison.findViewWithTag("report-preview-text");
                String original=body.getText().toString();
                int hidden=original.split("• ",-1).length-1;
                require(original.contains(a.getString(R.string.demo_hide)+" · "+hidden),"Hidden total matches list");
                query.setText("• ");
                Button forward=comparison.findViewWithTag("report-next");
                require(forward.isEnabled()&&forward.performClick(),"Advance comparison match");
                query.setText(hiddenControl);
                android.text.Spanned result=(android.text.Spanned)body.getText();
                android.text.style.BackgroundColorSpan[] hits=result.getSpans(0,result.length(),android.text.style.BackgroundColorSpan.class);
                require(hits.length==1&&result.getSpanStart(hits[0])==original.indexOf(hiddenControl),"Find hidden control");
                query.setText("absent-abc-432");
                require(!forward.isEnabled(),"No next result for unknown control");
                query.setText("");
                require(original.equals(body.getText().toString())&&screen.inventoryVisible(5),"Search preserves comparison and worksheet");
                confirm.cancel();
                require(screen.sizeSelector().getSelectedItemPosition()==oldSize
                    &&screen.sectorSelector().getSelectedItemPosition()==oldSector,"Cancel keeps profile");
                CheckBox mark=a.getWindow().getDecorView().findViewWithTag("review-mark-3");
                mark.performClick();
                screen.onActivityResult(MainActivity.DEMO_PROFILE,Activity.RESULT_OK,selected);
                AlertDialog marked=screen.currentWorksheetDialog();
                require(!containsText(marked.getWindow().getDecorView(),"• 4. "+hiddenControl),"Marked control stays visible");
                marked.cancel();
                mark.performClick();
                screen.onActivityResult(MainActivity.DEMO_PROFILE,Activity.RESULT_OK,selected);
                screen.currentWorksheetDialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            });
            waitForIdleSync();
            mainCheck(()->{
                require(company.contentEquals(requiredField(a,R.string.company).getText()),"Keep unsaved company");
                require(!requiredCheck(a,R.string.enterprise_authorization).isChecked()
                    &&!requiredCheck(a,R.string.permission).isChecked(),"No demo consent");
                stage="ui-scope-fields";
                requiredField(a,R.string.enterprise_scope).setText(scope);
                requiredField(a,R.string.domain).setText(domain);
                // Consent flags are set only for a local save/load test.
                // No domain check or network audit is started.
                requiredCheck(a,R.string.enterprise_authorization).setChecked(true);
                requiredCheck(a,R.string.permission).setChecked(true);
            });
            stage="ui-profile-filter";
            mainCheck(()->{
                MainActivity screen=(MainActivity)a;
                require(screen.sizeSelector().getSelectedItemPosition()==1&&screen.sectorSelector().getSelectedItemPosition()==4,"Profile selection");
                require(!screen.inventoryVisible(5)&&screen.inventoryVisible(2),"School inventory");
                stage="ui-priority-status";
                View root=a.getWindow().getDecorView();
                ViewGroup links=root.findViewWithTag("priority-links");
                require(links.getChildCount()==3,"Three live school priorities");
                int focus=CompanyProfile.priorities(4)[0];
                EditText note=root.findViewWithTag("review-note-"+focus);
                android.widget.Spinner state=root.findViewWithTag("review-state-"+focus);
                String[] filters=a.getResources().getStringArray(R.array.review_filters);
                String[] labels=a.getResources().getStringArray(R.array.states);
                String secret="Synthetic restricted evidence 169";
                note.setText(secret);
                require(containsText(links.getChildAt(0),filters[ReviewIndex.DRAFT])&&!containsText(links,secret),"Draft stays private");
                state.setSelection(2);
                note.setText("");
                require(containsText(links.getChildAt(0),filters[ReviewIndex.MISSING]),"Missing evidence reminder");
                state.setSelection(4);
                note.setText("  ");
                require(containsText(links.getChildAt(0),filters[ReviewIndex.REASON]),"Missing reason reminder");
                state.setSelection(3);
                note.setText(secret);
                CheckBox marked=root.findViewWithTag("review-mark-"+focus);
                marked.performClick();
                require(containsText(links.getChildAt(0),filters[ReviewIndex.MARKED]),"Marked priority");
                screen.onActivityResult(MainActivity.DEMO_PROFILE,Activity.RESULT_OK,
                    new Intent().putExtra("demoSector","education").putExtra("demoSize","large"));
                AlertDialog proposal=screen.currentWorksheetDialog();
                View body=proposal.getWindow().getDecorView();
                require(containsText(body,a.getString(R.string.worksheet_priorities))
                    &&containsText(body,labels[3]+" · "+filters[ReviewIndex.MARKED])&&!containsText(body,secret),
                    "Comparison uses worksheet status without private text");
                proposal.cancel();
                require(secret.contentEquals(note.getText())&&state.getSelectedItemPosition()==3,"Cancel preserves evidence");
                marked.performClick();state.setSelection(0);note.setText("");
                require(containsText(links.getChildAt(0),labels[0]),"Unassessed priority restored");
                Intent general=new Intent().putExtra("demoSector","general").putExtra("demoSize","unspecified");
                screen.onActivityResult(MainActivity.DEMO_PROFILE,Activity.RESULT_OK,general);
                AlertDialog expanded=screen.currentWorksheetDialog();
                require(containsText(expanded.getWindow().getDecorView(),a.getString(R.string.demo_show)),
                    "General profile reveals filtered rows");
                expanded.cancel();
                screen.fullSelector().performClick();
                require(screen.inventoryVisible(5),"Full inventory on demand");
                screen.onActivityResult(MainActivity.DEMO_PROFILE,Activity.RESULT_OK,general);
                AlertDialog unchanged=screen.currentWorksheetDialog();
                require(containsText(unchanged.getWindow().getDecorView(),a.getString(R.string.demo_unchanged)),
                    "Full view keeps all rows");
                unchanged.cancel();
                Button pending=button(a.getWindow().getDecorView(),a.getString(R.string.review_pending,30));
                require(pending!=null&&pending.performClick(),"Open first pending control");
                screen.fullSelector().performClick();
                require(!screen.inventoryVisible(5),"Return to profile");
                stage="ui-review-documentation";
                View worksheetRoot=a.getWindow().getDecorView();
                android.widget.Spinner firstState=worksheetRoot.findViewWithTag("review-state-0");
                EditText firstNote=worksheetRoot.findViewWithTag("review-note-0");
                Button missingLink=worksheetRoot.findViewWithTag("review-missing");
                Button reasonLink=worksheetRoot.findViewWithTag("review-reasons");
                require(missingLink.getVisibility()==View.GONE&&reasonLink.getVisibility()==View.GONE,"No gaps before assessment");
                Button unfinished=worksheetRoot.findViewWithTag("review-incomplete");
                firstNote.setText("\u00a0\u200b");
                require(unfinished.getVisibility()==View.GONE,"Untouched controls excluded");
                firstNote.setText("Synthetic private note");
                require(unfinished.getVisibility()==View.VISIBLE&&unfinished.performClick(),"Note awaiting assessment");
                AlertDialog incompleteDialog=screen.currentWorksheetDialog();
                View incompleteRoot=incompleteDialog.getWindow().getDecorView();
                android.widget.Spinner incompleteFilter=incompleteRoot.findViewWithTag("review-filter");
                ViewGroup incompleteRows=incompleteRoot.findViewWithTag("review-rows");
                require(incompleteFilter.getSelectedItemPosition()==ReviewIndex.INCOMPLETE&&incompleteRows.getChildCount()==1,"One incomplete control");
                require(!((Button)incompleteRows.getChildAt(0)).getText().toString().contains("Synthetic private note"),"Do not display note in index");
                incompleteFilter.setSelection(ReviewIndex.DRAFT);
                ((EditText)incompleteRoot.findViewWithTag("review-search")).setText("1");
                require(incompleteRows.getChildCount()==1&&incompleteRows.getChildAt(0).performClick(),"Open draft");
                firstState.setSelection(1);
                firstNote.setText("Synthetic assessed note");
                require(unfinished.getVisibility()==View.GONE,"Assessed note leaves list");
                worksheetRoot.findViewWithTag("review-return").performClick();
                AlertDialog updatedDrafts=screen.currentWorksheetDialog();
                require(((ViewGroup)updatedDrafts.getWindow().getDecorView().findViewWithTag("review-rows")).getChildCount()==0,"No stale draft");
                updatedDrafts.dismiss();
                firstNote.setText("\u00a0\u200b");
                require(unfinished.getVisibility()==View.VISIBLE,"Missing evidence included");
                require(missingLink.getVisibility()==View.VISIBLE&&missingLink.performClick(),"Whitespace is not evidence");
                AlertDialog gaps=screen.currentWorksheetDialog();
                View gapRoot=gaps.getWindow().getDecorView();
                require(((android.widget.Spinner)gapRoot.findViewWithTag("review-filter")).getSelectedItemPosition()==ReviewIndex.MISSING
                    &&((ViewGroup)gapRoot.findViewWithTag("review-rows")).getChildCount()==1,"Only missing evidence");
                gaps.dismiss();
                firstNote.setText("Synthetic record");
                require(missingLink.getVisibility()==View.GONE,"Note closes gap");
                firstState.setSelection(4);
                firstNote.setText("");
                require(unfinished.getVisibility()==View.VISIBLE,"Missing reason included");
                require(reasonLink.getVisibility()==View.VISIBLE&&reasonLink.performClick(),"Missing reason");
                AlertDialog reasonsDialog=screen.currentWorksheetDialog();
                View reasonsRoot=reasonsDialog.getWindow().getDecorView();
                require(((android.widget.Spinner)reasonsRoot.findViewWithTag("review-filter")).getSelectedItemPosition()==ReviewIndex.REASON
                    &&((ViewGroup)reasonsRoot.findViewWithTag("review-rows")).getChildCount()==1,"Only missing reasons");
                reasonsDialog.dismiss();
                firstNote.setText("Synthetic reason");
                require(reasonLink.getVisibility()==View.GONE,"Reason closes gap");
                firstState.setSelection(0);
                firstNote.setText("");
                stage="ui-review-navigation";
                screen.fullSelector().performClick();
                android.widget.Spinner fourthState=worksheetRoot.findViewWithTag("review-state-3");
                firstState.setSelection(2);
                fourthState.setSelection(3);
                firstNote.setText("Synthetic partial QX42 qx42");
                stage="ui-review-follow-up";
                Button follow=worksheetRoot.findViewWithTag("review-follow-up");
                String followLabel=filters[ReviewIndex.FOLLOW_UP];
                require((followLabel+" (30)").contentEquals(follow.getText())&&follow.performClick(),"Unique follow-up total");
                AlertDialog followDialog=screen.currentWorksheetDialog();
                View followRoot=followDialog.getWindow().getDecorView();
                ViewGroup followRows=followRoot.findViewWithTag("review-rows");
                require(((android.widget.Spinner)followRoot.findViewWithTag("review-filter")).getSelectedItemPosition()==ReviewIndex.FOLLOW_UP
                    &&followRows.getChildCount()==30&&!containsText(followRows,"QX42"),"One row per control, private notes omitted");
                CheckBox sort=followRoot.findViewWithTag("review-issues-first");
                require(sort.isChecked()&&((Button)followRows.getChildAt(0)).getText().toString().startsWith("4. ")
                    &&((Button)followRows.getChildAt(1)).getText().toString().startsWith("1. "),"Failed then partial");
                sort.performClick();
                require(((Button)followRows.getChildAt(0)).getText().toString().startsWith("1. "),"Numeric order");
                sort.performClick();
                require(followRows.getChildAt(0).performClick(),"Open failed control");
                View failedCard=worksheetRoot.findViewWithTag("profile-control-3");
                require(!failedCard.findViewWithTag("review-previous").isEnabled()
                    &&failedCard.findViewWithTag("review-next").performClick(),"Step to partial control");
                View partialCard=worksheetRoot.findViewWithTag("profile-control-0");
                require(partialCard.findViewWithTag("review-previous").performClick(),"Back to failed control");
                require(failedCard.findViewWithTag("review-return").performClick(),"Return to sorted results");
                followDialog=screen.currentWorksheetDialog();
                followRoot=followDialog.getWindow().getDecorView();
                followRows=followRoot.findViewWithTag("review-rows");
                require(((CheckBox)followRoot.findViewWithTag("review-issues-first")).isChecked(),"Keep sort preference");
                ((EditText)followRoot.findViewWithTag("review-search")).setText("4");
                require(followRows.getChildCount()==1,"Failure with missing note counted once");
                followDialog.dismiss();
                firstState.setSelection(1);
                firstNote.setText("Synthetic documented pass");
                require((followLabel+" (29)").contentEquals(follow.getText()),"Documented pass leaves follow-up");
                CheckBox firstMark=worksheetRoot.findViewWithTag("review-mark-0");
                firstMark.performClick();
                require((followLabel+" (30)").contentEquals(follow.getText()),"Manual mark restores follow-up");
                firstMark.performClick();
                firstState.setSelection(2);
                firstNote.setText("Synthetic partial QX42 qx42");
                stage="ui-review-navigation";
                Button previewLink=worksheetRoot.findViewWithTag("report-preview");
                require(previewLink.performClick(),"Open local report preview");
                AlertDialog previewDialog=screen.currentWorksheetDialog();
                android.widget.TextView previewBody=previewDialog.getWindow().getDecorView().findViewWithTag("report-preview-text");
                String previewText=previewBody.getText().toString();
                String[] previewStates=a.getResources().getStringArray(R.array.states);
                require(previewBody.isTextSelectable()&&previewText.contains(a.getString(R.string.report_followup))
                    &&previewText.contains(previewStates[3]+" · 4\n")&&previewText.contains(previewStates[2]+" · 1\n")
                    &&previewText.contains(a.getResources().getStringArray(R.array.review_filters)[ReviewIndex.MISSING]+" · 4\n"),"Preview groups");
                View previewRoot=previewDialog.getWindow().getDecorView();
                EditText reportQuery=previewRoot.findViewWithTag("report-search");
                Button reportNext=previewRoot.findViewWithTag("report-next");
                Button reportPrev=previewRoot.findViewWithTag("report-prev");
                reportQuery.setText("qX42");
                require(!reportPrev.isEnabled()&&reportNext.isEnabled()&&reportNext.performClick(),"Second report match");
                android.text.Spanned highlighted=(android.text.Spanned)previewBody.getText();
                android.text.style.BackgroundColorSpan[] active=highlighted.getSpans(0,highlighted.length(),android.text.style.BackgroundColorSpan.class);
                require(active.length==1&&highlighted.getSpanStart(active[0])==previewText.indexOf("qx42"),"Highlight exact offset");
                require(reportPrev.performClick()&&!reportPrev.isEnabled(),"First report match");
                reportQuery.setText("absent-abc-432");
                require(!reportNext.isEnabled()&&!reportPrev.isEnabled(),"Missing report term");
                reportQuery.setText("");
                require(previewText.equals(previewBody.getText().toString())&&highlighted.getSpans(0,highlighted.length(),android.text.style.BackgroundColorSpan.class).length==0,"Clear without editing");
                previewDialog.dismiss();
                require(firstState.getSelectedItemPosition()==2&&fourthState.getSelectedItemPosition()==3,"Read-only preview");
                Button issuesLink=worksheetRoot.findViewWithTag("review-issues");
                require(issuesLink.getVisibility()==View.VISIBLE&&issuesLink.performClick(),"Open partial and failed controls");
                ViewGroup issueRows=screen.currentWorksheetDialog().getWindow().getDecorView().findViewWithTag("review-rows");
                require(issueRows.getChildCount()==2&&issueRows.getChildAt(0).performClick(),"Two issues");
                Button resume=worksheetRoot.findViewWithTag("review-resume");
                require(resume.getVisibility()==View.VISIBLE&&resume.performClick()
                    &&containsText(worksheetRoot.findViewWithTag("review-position"),a.getString(R.string.review_position,1,2)),
                    "Resume current matching control");
                require(!worksheetRoot.findViewWithTag("review-previous").isEnabled(),"First result boundary");
                require(worksheetRoot.findViewWithTag("review-next").performClick(),"Next matching result");
                View fourthCard=worksheetRoot.findViewWithTag("profile-control-3");
                require(!fourthCard.findViewWithTag("review-next").isEnabled(),"Skip controls and stop at end");
                require(fourthCard.findViewWithTag("review-previous").performClick(),"Previous matching result");
                firstState.setSelection(1);
                firstNote.setText("Synthetic resolved");
                require(containsText(worksheetRoot.findViewWithTag("review-position"),a.getString(R.string.review_outside,1))
                    &&resume.performClick(),"Resume next after resolving current issue");
                require(containsText(fourthCard.findViewWithTag("review-position"),a.getString(R.string.review_position,1,1)),
                    "Updated result position");
                require(!fourthCard.findViewWithTag("review-previous").isEnabled(),"Resolved result excluded");
                fourthState.setSelection(0);
                firstState.setSelection(0);
                firstNote.setText("");
                require(issuesLink.getVisibility()==View.GONE&&resume.getVisibility()==View.GONE,"No remaining issues");
                screen.fullSelector().performClick();
                stage="ui-review-index";
                Button openIndex=button(a.getWindow().getDecorView(),a.getString(R.string.review_index));
                require(openIndex!=null&&openIndex.performClick(),"Open control index");
                AlertDialog reviewDialog=screen.currentWorksheetDialog();
                View reviewRoot=reviewDialog.getWindow().getDecorView();
                EditText reviewSearch=reviewRoot.findViewWithTag("review-search");
                ViewGroup reviewRows=reviewRoot.findViewWithTag("review-rows");
                require(reviewRows.getChildCount()>0&&reviewRows.getChildCount()<30,"Profile index size");
                reviewSearch.setText("1, 4, 1");
                require(reviewRows.getChildCount()==1,"List excludes hidden and duplicate controls");
                reviewSearch.setText("1-31");
                require(reviewRows.getChildCount()>0&&reviewRows.getChildCount()<30,"Range respects profile");
                reviewSearch.setText("4");
                require(reviewRows.getChildCount()==0,"Hidden pipeline control excluded");
                reviewSearch.setText("1");
                require(reviewRows.getChildCount()==1&&reviewRows.getChildAt(0).performClick(),"Exact control jump");
                require(!reviewDialog.isShowing()&&!screen.fullSelector().isChecked(),"Keep selected profile");
                require(!worksheetRoot.findViewWithTag("review-next").isEnabled(),"Exact query limits navigation");
                stage="ui-review-marks";
                screen.fullSelector().performClick();
                CheckBox marker=a.getWindow().getDecorView().findViewWithTag("review-mark-3");
                marker.performClick();
                screen.fullSelector().performClick();
                require(marker.isChecked()&&marker.getVisibility()==View.VISIBLE,"Marked item retained");
                Button markedList=a.getWindow().getDecorView().findViewWithTag("review-marked-list");
                require(markedList.getVisibility()==View.VISIBLE&&markedList.performClick(),"Marked shortcut");
                AlertDialog markedDialog=screen.currentWorksheetDialog();
                ViewGroup markedRows=markedDialog.getWindow().getDecorView().findViewWithTag("review-rows");
                require(markedRows.getChildCount()==1,"Marked filter");
                View markedRoot=markedDialog.getWindow().getDecorView();
                CheckBox only=markedRoot.findViewWithTag("review-marked-only");
                android.widget.Spinner statesFilter=markedRoot.findViewWithTag("review-filter");
                EditText markedSearch=markedRoot.findViewWithTag("review-search");
                require(only.isChecked(),"Marked shortcut sets checkbox");
                statesFilter.setSelection(ReviewIndex.ISSUES);
                markedSearch.setText("4");
                require(markedRows.getChildCount()==0,"No marked issues");
                statesFilter.setSelection(ReviewIndex.PENDING);
                markedSearch.setText("1, 4-4");
                require(markedRows.getChildCount()==1,"List respects marked pending subset");
                markedSearch.setText("1");
                require(markedRows.getChildCount()==0,"Unmarked pending hidden");
                require(statesFilter.getSelectedItemPosition()==ReviewIndex.PENDING
                    &&statesFilter.getItemAtPosition(ReviewIndex.PENDING).toString().endsWith("(0)")
                    &&only.getText().toString().endsWith("(0)"),"Search updates marked totals");
                only.performClick();
                require(statesFilter.getItemAtPosition(ReviewIndex.PENDING).toString().endsWith("(1)")
                    &&statesFilter.getItemAtPosition(ReviewIndex.ISSUES).toString().endsWith("(0)"),"Counts follow marked toggle");
                require(markedRows.getChildCount()==1&&statesFilter.getSelectedItemPosition()==ReviewIndex.PENDING,"Keep filter and query");
                markedSearch.setText("1, 4");
                Button batch=markedRoot.findViewWithTag("review-batch");
                Button undoBatch=markedRoot.findViewWithTag("review-undo");
                CheckBox addedMark=worksheetRoot.findViewWithTag("review-mark-0");
                require(batch.getVisibility()==View.VISIBLE&&batch.performClick()
                    &&addedMark.isChecked()&&marker.isChecked()&&batch.getVisibility()==View.GONE,"Mark only new matches");
                markedSearch.setText("4");
                require(undoBatch.getVisibility()==View.VISIBLE&&undoBatch.performClick()
                    &&!addedMark.isChecked()&&marker.isChecked()&&undoBatch.getVisibility()==View.GONE,
                    "Undo after search preserves earlier marks");
                Button redoBatch=markedRoot.findViewWithTag("review-redo");
                require(redoBatch.getVisibility()==View.VISIBLE&&redoBatch.getText().toString().endsWith("\n1")
                    &&redoBatch.performClick()&&addedMark.isChecked()&&marker.isChecked()
                    &&redoBatch.getVisibility()==View.GONE,"Redo original batch outside search");
                require(undoBatch.performClick()&&!addedMark.isChecked()&&marker.isChecked(),"Undo restored batch");
                only.performClick();
                markedSearch.setText("4");
                require(markedRows.getChildCount()==1,"Marked pending match");
                Button unmark=markedRoot.findViewWithTag("review-unmark");
                require(unmark.getVisibility()==View.VISIBLE&&unmark.getText().toString().endsWith("\n4")
                    &&unmark.performClick()&&!marker.isChecked()&&markedRows.getChildCount()==0,
                    "Unmark only filtered results");
                require(undoBatch.performClick()&&marker.isChecked()&&markedRows.getChildCount()==1,
                    "Restore filtered marks");
                require(redoBatch.performClick()&&!marker.isChecked()&&undoBatch.performClick()
                    &&marker.isChecked()&&markedRows.getChildCount()==1,"Redo and undo removal");
                markedRows.getChildAt(0).performClick();
                Button backToResults=a.getWindow().getDecorView().findViewWithTag("review-return");
                require(backToResults!=null&&backToResults.performClick(),"Return to filtered results");
                AlertDialog returned=screen.currentWorksheetDialog();
                View returnedRoot=returned.getWindow().getDecorView();
                EditText returnedQuery=returnedRoot.findViewWithTag("review-search");
                android.widget.Spinner returnedFilter=returnedRoot.findViewWithTag("review-filter");
                CheckBox returnedMarks=returnedRoot.findViewWithTag("review-marked-only");
                ViewGroup returnedRows=returnedRoot.findViewWithTag("review-rows");
                require(returnedQuery.getText().toString().equals("4")&&returnedMarks.isChecked()
                    &&returnedFilter.getSelectedItemPosition()==ReviewIndex.PENDING&&returnedRows.getChildCount()==1,"Restore all criteria");
                returned.getButton(AlertDialog.BUTTON_NEUTRAL).performClick();
                require(returned.isShowing()&&returnedQuery.length()==0&&!returnedMarks.isChecked()
                    &&returnedFilter.getSelectedItemPosition()==ReviewIndex.ALL&&returnedRows.getChildCount()>1&&marker.isChecked(),"Clear only filters");
                require(a.getWindow().getDecorView().findViewWithTag("review-return")==null
                    &&resume.getVisibility()==View.GONE&&!resume.hasOnClickListeners(),"Forget previous query and resume target");
                returnedMarks.performClick();
                returnedQuery.setText("4");
                returnedRows.getChildAt(0).performClick();
                marker.performClick();
                AlertDialog hiddenResult=screen.currentWorksheetDialog();
                require(hiddenResult.isShowing()&&((ViewGroup)hiddenResult.getWindow().getDecorView().findViewWithTag("review-rows")).getChildCount()==0,"Hidden card returns to updated results");
                hiddenResult.dismiss();
                require(!marker.isChecked()&&markedList.getVisibility()==View.GONE,"Remove last mark");
                ((CheckBox)a.getWindow().getDecorView().findViewWithTag("review-mark-0")).performClick();
            });
            stage="ui-sbom-import";
            File sbom=new File(ctx.getCacheDir(),"ci-inventory.json");
            String inventory="{\"bomFormat\":\"CycloneDX\",\"specVersion\":\"1.6\",\"version\":1,\"components\":["
                +"{\"type\":\"library\",\"name\":\"CI public\",\"version\":\"1.2.3\",\"purl\":\"pkg:npm/sample@1.2.3\"},"
                +"{\"type\":\"library\",\"name\":\"CI private\",\"version\":\"2.0\"}]}";
            try{
                try(FileOutputStream stream=new FileOutputStream(sbom)){stream.write(inventory.getBytes(StandardCharsets.UTF_8));}
                Intent selected=new Intent().setData(android.net.Uri.fromFile(sbom));
                // Deliver a synthetic local picker result in-process; no external provider or grant.
                mainCheck(()->((MainActivity)a).onActivityResult(412,Activity.RESULT_CANCELED,selected));
                mainCheck(()->((MainActivity)a).onActivityResult(412,Activity.RESULT_OK,selected));
                dialogNode(a,a.getString(R.string.sbom_summary,2,2,0,1,0,100),true,false);
                dialogNode(a,a.getString(android.R.string.ok),false,true);
                dialogNode(a,a.getString(R.string.net_import),false,true);
                dialogNode(a,a.getString(R.string.net_import),false,true);
                dialogNode(a,a.getString(R.string.sbom_added,2),false,false);
                dialogNode(a,a.getString(android.R.string.ok),false,true);
                stage="ui-sbom-duplicate";
                mainCheck(()->((MainActivity)a).onActivityResult(412,Activity.RESULT_OK,selected));
                dialogNode(a,a.getString(R.string.sbom_summary,2,0,0,1,2,98),true,false);
                dialogNode(a,a.getString(android.R.string.ok),false,true);
                stage="ui-sbom-cancel-confirmation";
                String other="{\"bomFormat\":\"CycloneDX\",\"specVersion\":\"1.6\",\"version\":1,\"components\":[{\"type\":\"library\",\"name\":\"CI cancelled\",\"version\":\"1.0\"}]}";
                try(FileOutputStream stream=new FileOutputStream(sbom)){stream.write(other.getBytes(StandardCharsets.UTF_8));}
                mainCheck(()->((MainActivity)a).onActivityResult(412,Activity.RESULT_OK,selected));
                dialogNode(a,a.getString(R.string.sbom_summary,1,1,0,1,0,98),true,false);
                dialogNode(a,a.getString(android.R.string.ok),false,true);
                dialogNode(a,a.getString(R.string.net_import),false,true);
                dialogNode(a,a.getString(android.R.string.cancel),false,true);
                stage="ui-sbom-invalid-preserves-worksheet";
                try(FileOutputStream stream=new FileOutputStream(sbom)){stream.write("{\"broken\":".getBytes(StandardCharsets.UTF_8));}
                mainCheck(()->((MainActivity)a).onActivityResult(412,Activity.RESULT_OK,selected));
                dialogNode(a,a.getString(R.string.sbom_error),false,false);
                dialogNode(a,a.getString(android.R.string.ok),false,true);
                stage="ui-sbom-capacity";
                org.json.JSONArray many=new org.json.JSONArray();
                for(int i=0;i<99;i++)many.put(new JSONObject().put("type","library").put("name","CI capacity "+i).put("version","1.0"));
                String overflow=new JSONObject().put("bomFormat","CycloneDX").put("specVersion","1.6").put("version",1).put("components",many).toString();
                try(FileOutputStream stream=new FileOutputStream(sbom)){stream.write(overflow.getBytes(StandardCharsets.UTF_8));}
                mainCheck(()->((MainActivity)a).onActivityResult(412,Activity.RESULT_OK,selected));
                dialogNode(a,a.getString(R.string.sbom_summary,99,99,0,99,0,98),true,false);
                dialogNode(a,a.getString(android.R.string.ok),false,true);
                mainCheck(()->{
                    AlertDialog picker=((MainActivity)a).currentWorksheetDialog();
                    require(picker!=null&&picker.isShowing()&&picker.getListView()!=null,"Capacity picker");
                    require(picker.getListView().getCheckedItemCount()==0,"Overflow must not preselect components");
                });
                dialogNode(a,a.getString(android.R.string.cancel),false,true);
            }finally{sbom.delete();}
            stage="ui-auto-offline-guard";
            android.net.ConnectivityManager cm=a.getSystemService(android.net.ConnectivityManager.class);
            if(cm!=null&&cm.getActiveNetwork()==null){
                press(a,a.getString(R.string.auto_title));
                dialogNode(a,a.getString(R.string.feed_offline),false,false);
                dialogNode(a,a.getString(android.R.string.ok),false,true);
            }
            stage="ui-reset-cancel";
            press(a,a.getString(R.string.audit_new));
            dialogNode(a,a.getString(R.string.audit_new_confirm),false,false);
            dialogNode(a,a.getString(android.R.string.cancel),false,true);
            mainCheck(()->require(company.contentEquals(requiredField(a,R.string.company).getText()),"Cancel preserves worksheet"));
            stage="ui-bookmark-save";
            mainCheck(()->{
                View root=a.getWindow().getDecorView();
                require(root.findViewWithTag("review-marked-list").performClick(),"Open marked controls");
                View panel=((MainActivity)a).currentWorksheetDialog().getWindow().getDecorView();
                ((android.widget.Spinner)panel.findViewWithTag("review-filter")).setSelection(ReviewIndex.PENDING);
                ((CheckBox)panel.findViewWithTag("review-issues-first")).setChecked(true);
                ((EditText)panel.findViewWithTag("review-search")).setText("000001");
                ViewGroup rows=panel.findViewWithTag("review-rows");
                require(rows.getChildCount()==1&&rows.getChildAt(0).performClick(),"Select private query result");
            });
            stage="ui-save-new";
            press(a,a.getString(R.string.vault_save));
            dialogNode(a,a.getString(R.string.audit_save_new),false,true);
            dialogNode(a,a.getString(R.string.vault_done),true,false);
            dialogNode(a,a.getString(android.R.string.ok),false,true);
            List<AuditVault.Slot> saved=vault.list();
            require(saved.size()==1&&saved.get(0).readable,"One saved worksheet");
            JSONObject json=SourcePayload.parseObject(vault.read(saved.get(0)),AuditVault.MAX);
            require(company.equals(json.getString("company"))&&scope.equals(json.getString("scope"))&&domain.equals(json.getString("domain")),"Saved worksheet");
            JSONObject bookmark=json.getJSONObject("reviewBookmark");
            require(bookmark.length()==4&&bookmark.getInt("control")==1&&bookmark.getBoolean("markedOnly")
                &&bookmark.getBoolean("issuesFirst")&&"pending".equals(bookmark.getString("filter"))
                &&!bookmark.has("query"),"Bookmark includes no search text");
            require("small".equals(json.getString("companySize"))&&"education".equals(json.getString("companySector")),"Saved profile");
            require(json.getJSONArray("controls").getJSONObject(0).getBoolean("marked"),"Encrypted mark");
            require(json.getJSONArray("controls").getJSONObject(0).getInt("state")==0,"No assessment from mark");
            json.getJSONArray("controls").getJSONObject(1).remove("marked");
            require(!json.has("authorized")&&!json.has("scopeAuthorized"),"No saved consent flags");
            org.json.JSONArray imported=json.getJSONArray("records");
            require(imported.length()==2,"Two imported assets persisted");
            JSONObject pub=imported.getJSONObject(0),priv=imported.getJSONObject(1);
            require("CI public".equals(pub.getString("product"))&&"sample".equals(pub.getString("osvPackage")),"Mapped asset");
            require("CI private".equals(priv.getString("product"))&&priv.getString("osvPackage").isEmpty(),"Unmapped asset");
            require(pub.getInt("sbomIndex")==0&&priv.getInt("sbomIndex")==1&&pub.getString("sbomHash").matches("[a-f0-9]{64}")&&pub.getString("sbomHash").equals(priv.getString("sbomHash")),"Persisted import provenance");
            stage="ui-legacy-history-fixture";
            // Schema-1 history without the later quality marker, using a synthetic
            // backwards device-clock adjustment. No source requests are performed.
            JSONObject history=new JSONObject().put("schema",1).put("company",company).put("scope",scope).put("domain",domain)
                .put("started","2026-01-01T10:00:00Z").put("finished","2026-01-01T09:59:00Z")
                .put("stopped",true).put("truncated",false).put("total",2).put("eligible",1).put("selected",1)
                .put("done",1).put("queries",4).put("kevState",0).put("epssState",0)
                .put("kevVersion","").put("kevChecked","").put("epssModel","").put("epssDate","").put("epssChecked","");
            JSONObject historicalRow=new JSONObject().put("id",pub.getString("id")).put("name",pub.getString("name"))
                .put("product","CI public").put("version","1.2.3").put("eco","npm").put("package","sample").put("cpe","")
                .put("osvState",3).put("nvdState",0).put("registryState",0).put("osvCount",1).put("nvdCount",0)
                .put("osvChecked","2026-01-01T10:01:00Z").put("nvdChecked","").put("registry","npm")
                .put("publishedVersion","").put("publishedChecked","")
                .put("advisories",new org.json.JSONArray().put(new JSONObject().put("source","OSV").put("id","CI-ADVISORY")
                    .put("aliases","").put("modified","").put("fixed","").put("cvss","")))
                .put("scores",new org.json.JSONArray());
            history.put("rows",new org.json.JSONArray().put(historicalRow));
            json.put("historicalRun",history);
            vault.replace(saved.get(0),json.toString());
            stage="ui-reset-confirm";
            press(a,a.getString(R.string.audit_new));
            dialogNode(a,a.getString(R.string.audit_new),false,true);
            mainCheck(()->{
                require(requiredField(a,R.string.company).getText().length()==0,"Company reset");
                require(a.getWindow().getDecorView().findViewWithTag("review-return")==null,"Clear previous search");
                require(!((CheckBox)a.getWindow().getDecorView().findViewWithTag("review-mark-0")).isChecked(),"Clear mark");
                require(requiredField(a,R.string.enterprise_scope).getText().length()==0,"Scope reset");
                require(!requiredCheck(a,R.string.enterprise_authorization).isChecked(),"Scope consent reset");
                require(!requiredCheck(a,R.string.permission).isChecked(),"Domain consent reset");
            });
            require(vault.list().size()==1,"Reset preserves saved audit");
            stage="ui-load-confirm";
            press(a,a.getString(R.string.vault_load));
            dialogNode(a,company,true,true);
            dialogNode(a,a.getString(R.string.vault_load_confirm),true,false);
            dialogNode(a,a.getString(R.string.language_apply),false,true);
            dialogNode(a,a.getString(R.string.vault_done),false,false);
            dialogNode(a,a.getString(android.R.string.ok),false,true);
            mainCheck(()->{
                require(company.contentEquals(requiredField(a,R.string.company).getText()),"Restored company");
                View root=a.getWindow().getDecorView();
                require(root.findViewWithTag("review-resume").getVisibility()==View.VISIBLE
                    &&root.findViewWithTag("review-return").performClick(),"Restored review shortcut");
                AlertDialog review=((MainActivity)a).currentWorksheetDialog();
                View panel=review.getWindow().getDecorView();
                require(((EditText)panel.findViewWithTag("review-search")).length()==0
                    &&((CheckBox)panel.findViewWithTag("review-marked-only")).isChecked()
                    &&((CheckBox)panel.findViewWithTag("review-issues-first")).isChecked()
                    &&((android.widget.Spinner)panel.findViewWithTag("review-filter")).getSelectedItemPosition()==ReviewIndex.PENDING,
                    "Restore filters without query");
                review.dismiss();
                require(((CheckBox)a.getWindow().getDecorView().findViewWithTag("review-mark-0")).isChecked(),"Restored mark");
                require(!((CheckBox)a.getWindow().getDecorView().findViewWithTag("review-mark-1")).isChecked(),"Legacy default");
                require(scope.contentEquals(requiredField(a,R.string.enterprise_scope).getText()),"Restored scope");
                require(domain.contentEquals(requiredField(a,R.string.domain).getText()),"Restored domain");
                require(!requiredCheck(a,R.string.enterprise_authorization).isChecked(),"Scope requires renewed consent");
                require(!requiredCheck(a,R.string.permission).isChecked(),"Domain requires renewed consent");
            });
            stage="ui-legacy-history-resave";
            press(a,a.getString(R.string.vault_save));
            dialogNode(a,a.getString(R.string.audit_save_new),false,true);
            dialogNode(a,a.getString(R.string.vault_done),true,false);
            dialogNode(a,a.getString(android.R.string.ok),false,true);
            require(vault.list().size()==2,"Original and restored copy");
            for(AuditVault.Slot copy:vault.list()){
                JSONObject restored=SourcePayload.parseObject(vault.read(copy),AuditVault.MAX);
                JSONObject preserved=restored.getJSONObject("historicalRun");
                require(!preserved.has("qualityVersion"),"Legacy quality remains unverified");
                require(history.getString("finished").equals(preserved.getString("finished")),"Original clock retained");
                require(preserved.getJSONArray("rows").getJSONObject(0).getInt("osvState")==3,"Partial source state retained");
                require(preserved.getJSONArray("rows").getJSONObject(0).getJSONArray("advisories").getJSONObject(0).getString("id").equals("CI-ADVISORY"),"Legacy advisory retained");
                require(restored.getJSONArray("records").length()==2,"Inventory retained");
            }

        }finally{
            runOnMainSync(a::finish);waitForIdleSync();
            for(AuditVault.Slot row:vault.list())vault.remove(row);
        }
        require(vault.list().isEmpty(),"Interactive cleanup");
    }

    private void recreateWorksheet(Context ctx,SharedPreferences settings)throws Exception{
        Intent intent=new Intent(Intent.ACTION_MAIN).setClass(ctx,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        Activity first=startActivitySync(intent),next=null;
        ActivityMonitor monitor=addMonitor(MainActivity.class.getName(),null,false);
        try{
            stage="ui-recreate-prepare";
            mainCheck(()->{
                requiredField(first,R.string.company).setText("CI català 例");
                ((MainActivity)first).sizeSelector().setSelection(2);
                ((MainActivity)first).sectorSelector().setSelection(3);
                ((CheckBox)first.getWindow().getDecorView().findViewWithTag("review-mark-0")).performClick();
                requiredField(first,R.string.domain).setText("example.invalid");
                requiredField(first,R.string.enterprise_scope).setText("Initial fixture");
                CheckBox scope=requiredCheck(first,R.string.enterprise_authorization);
                CheckBox domain=requiredCheck(first,R.string.permission);
                scope.setChecked(true);domain.setChecked(true);
                requiredField(first,R.string.enterprise_scope).setText("Revised fixture");
                require(!scope.isChecked()&&!domain.isChecked(),"Scope change clears both grants");
            });
            stage="ui-recreate-language";
            require(settings.edit().putString("language","ca").putBoolean("automatic_mode",true).commit(),"Changed preferences");
            runOnMainSync(first::recreate);
            next=monitor.waitForActivityWithTimeout(20000);
            require(next!=null&&next!=first,"Activity recreated");
            final Activity restored=next;
            waitForIdleSync();
            stage="ui-recreate-verify";
            verifyMode(restored,true);
            mainCheck(()->{
                require("ca".equals(restored.getResources().getConfiguration().getLocales().get(0).getLanguage()),"Applied locale");
                require(((MainActivity)restored).sizeSelector().getSelectedItemPosition()==2,"Recreated size");
                require(((MainActivity)restored).sectorSelector().getSelectedItemPosition()==3,"Recreated sector");
                require(((CheckBox)restored.getWindow().getDecorView().findViewWithTag("review-mark-0")).isChecked(),"Recreated mark");
                require("CI català 例".contentEquals(requiredField(restored,R.string.company).getText()),"Recreated company");
                require("example.invalid".contentEquals(requiredField(restored,R.string.domain).getText()),"Recreated domain");
                require("Revised fixture".contentEquals(requiredField(restored,R.string.enterprise_scope).getText()),"Recreated scope");
                require(!requiredCheck(restored,R.string.enterprise_authorization).isChecked(),"Recreated scope consent");
                require(!requiredCheck(restored,R.string.permission).isChecked(),"Recreated domain consent");
                require((restored.getWindow().getAttributes().flags&WindowManager.LayoutParams.FLAG_SECURE)!=0,"Secure replacement window");
            });
        }finally{
            removeMonitor(monitor);
            if(next!=null)runOnMainSync(next::finish);
            else runOnMainSync(first::finish);
            waitForIdleSync();
        }
    }

    private static void checkFieldActions(View view,int[] counts){
        if(view instanceof Button){
            String label=((Button)view).getText().toString();
            if("?".equals(label)||"▾".equals(label)){
                CharSequence description=view.getContentDescription();
                int minimum=Math.round(48*view.getResources().getDisplayMetrics().density);
                if(description==null||description.toString().trim().length()<2||!view.isClickable()
                        ||view.getLayoutParams().width<minimum||view.getLayoutParams().height<minimum)
                    throw new AssertionError("Contextual action accessibility");
                counts["?".equals(label)?0:1]++;
            }
        }
        if(view instanceof ViewGroup){
            ViewGroup group=(ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++)checkFieldActions(group.getChildAt(i),counts);
        }
    }

    private static boolean containsText(View view,String text){
        if(view instanceof android.widget.TextView&&((android.widget.TextView)view).getText().toString().contains(text))return true;
        if(view instanceof ViewGroup){
            ViewGroup group=(ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++)if(containsText(group.getChildAt(i),text))return true;
        }
        return false;
    }
    private void checkEducationPreview(Activity a,View root)throws Exception{
        int[] states=CompanyProfile.demoStates(2,4);
        int covered=0;
        for(int state:states)if(state>=1&&state<=3)covered++;
        require(containsText(root,a.getString(R.string.evidence_coverage,covered,states.length)),"Education coverage");
        String[] names=a.getResources().getStringArray(R.array.controls);
        String[] labels=a.getResources().getStringArray(R.array.states);
        for(int i:CompanyProfile.priorities(4))
            require(containsText(root,(i+1)+". "+names[i]+" · "+labels[states[i]]),"Education priorities");
    }
    private void demoProfileFixture(Context ctx,AuditVault vault)throws Exception{
        int slots=vault.list().size();
        DemoActivity a=(DemoActivity)startActivitySync(new Intent(ctx,DemoActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("demoSector","education").putExtra("demoSize","medium"));
        try{
            waitForIdleSync();
            mainCheck(()->{
                String report=a.demoPreview();
                require(report.contains("Escola Tramuntana")&&report.contains("portal.education.example")
                    &&report.contains("Luma Campus")&&!report.contains("Ventalis Data"),"Separate demo identity");
                require(report.contains(a.getString(R.string.demo_scale,4,160))
                    &&report.contains(a.getResources().getStringArray(R.array.sector_questions)[4]),"Demo scope");
                View root=a.findViewById(android.R.id.content);
                checkEducationPreview(a,root);
                require(guideButtons(root)==42,"Profile guides");
                require(button(root,a.getString(R.string.pdf_report)).performClick(),"Open demo report");
                AlertDialog dialog=a.currentWorksheetDialog();
                View panel=dialog.getWindow().getDecorView();
                EditText query=panel.findViewWithTag("report-search");
                query.setText("luma campus");
                android.widget.TextView body=panel.findViewWithTag("report-preview-text");
                android.text.Spanned marked=(android.text.Spanned)body.getText();
                require(marked.getSpans(0,marked.length(),android.text.style.BackgroundColorSpan.class).length==1,
                    "Demo search highlights the sector application");
                dialog.dismiss();
                require(report.equals(a.demoPreview()),"Search leaves demo unchanged");
            });
        }finally{runOnMainSync(a::finish);waitForIdleSync();}
        require(vault.list().size()==slots&&vault.readGuidance()==null,"Profile demo isolation");
    }
    private void demoReportFixture(Context ctx,AuditVault vault)throws Exception{
        int slots=vault.list().size();
        DemoActivity a=(DemoActivity)startActivitySync(new Intent(ctx,DemoActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try{
            waitForIdleSync();
            AtomicReference<String> report=new AtomicReference<>();
            runOnMainSync(()->report.set(a.demoPreview()));
            mainCheck(()->{
                View root=a.findViewById(android.R.id.content);
                require(guideButtons(root)==42,"All demo guide buttons");
                require(button(root,"📖").performClick(),"Open network documentation");
                AlertDialog dialog=a.currentWorksheetDialog();
                require(dialog!=null&&dialog.isShowing(),"Guide visible");
                require(button(dialog.getWindow().getDecorView(),"OPNsense · Firewall ↗")!=null,"Network manual");
                dialog.dismiss();
                require(button(dialog.getWindow().getDecorView(),"pfSense · Rules ↗")!=null,"Configuration manual");
                require(button(dialog.getWindow().getDecorView(),"Wikipedia · Computer network ↗")!=null,"Network article");
                require(button(dialog.getWindow().getDecorView(),"Windows Firewall · Rules ↗")!=null,"Windows manual");
                require(report.get().equals(a.demoPreview()),"Guide leaves demo unchanged");
            });
            String text=report.get();
            require(text.contains(a.getString(R.string.report_followup))&&text.contains(a.getResources().getStringArray(R.array.states)[3]+" · 2, 7, 10\n"),"Demo follow-up");
            require(text.startsWith(a.getString(R.string.demo_banner))&&text.contains("portal.ventalis.example"),"Demo identity");
            for(int id:new int[]{R.array.controls,R.array.asset_categories})
                for(String label:a.getResources().getStringArray(id))require(text.contains(label),"Demo coverage");
            String[] sample=a.getResources().getStringArray(R.array.demo_case);
            for(String value:sample)require(text.contains(value),"Demo evidence and remediation");
            require(text.contains(a.getString(R.string.priority_title))&&text.contains("BKP-01")&&text.contains("IAM-01"),"Demo links");
            require(vault.list().size()==slots&&vault.readGuidance()==null,"Demo storage isolation");
        }finally{runOnMainSync(a::finish);waitForIdleSync();}
    }
    private void launch(Context ctx,String code,boolean auto)throws Exception{
        Intent intent=new Intent(Intent.ACTION_MAIN).setClass(ctx,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        Activity activity=startActivitySync(intent);
        try{
            waitForIdleSync();
            AtomicReference<Throwable> error=new AtomicReference<>();
            runOnMainSync(()->{
                try{
                    if(!code.equals(activity.getResources().getConfiguration().getLocales().get(0).getLanguage()))throw new AssertionError("Activity language");
                    if((activity.getWindow().getAttributes().flags&WindowManager.LayoutParams.FLAG_SECURE)==0)throw new AssertionError("Secure window");
                    View content=activity.findViewById(android.R.id.content);
                    for(int key:new int[]{R.string.demo_load,R.string.settings,R.string.vault_save,R.string.recovery_title,R.string.bundle_export,R.string.bundle_import,R.string.evolution_title})
                        if(button(content,activity.getString(key))==null)throw new AssertionError("Missing action");
                    require(activity.getResources().getStringArray(R.array.business_activities).length==CompanyProfile.Activity.values().length,"Activity labels");
                    require(activity.getResources().getStringArray(R.array.company_sizes).length==4,"Sizes");
                    require(activity.getResources().getStringArray(R.array.sector_questions).length==CompanyProfile.SECTORS.length,"Sector prompts");
                    require(activity.getResources().getStringArray(R.array.company_sectors).length==CompanyProfile.SECTORS.length,"Sectors");
                    for(int sector=0;sector<CompanyProfile.SECTORS.length;sector++){
                        int last=-1;
                        for(int size=1;size<=3;size++){
                            CompanyProfile plan=new CompanyProfile(size,sector,false);
                            for(int focus:CompanyProfile.priorities(sector))require(plan.controls[focus],"Visible shortcut");
                            int count=0;
                            for(boolean shown:plan.controls)if(shown)count++;
                            for(boolean shown:plan.assets)if(shown)count++;
                            require(count>=last,"Size progression");last=count;
                            CompanyProfile complete=new CompanyProfile(size,sector,true);
                            for(boolean shown:complete.controls)require(shown,"Full checklist");
                            for(boolean shown:complete.assets)require(shown,"Full inventory");
                        }
                    }
                    require(!new CompanyProfile(1,1,false).assets[5]&&new CompanyProfile(1,11,false).assets[5],"Sector-specific pipelines");
                    if(guideButtons(content)!=42)throw new AssertionError("All worksheet guide buttons");
                    java.util.List<String> labels=java.util.Arrays.asList("A","A");
                    BackupBundle sample=new BackupBundle("{}",java.util.Arrays.asList("first","second"));
                    for(int opening=0;opening<2;opening++){
                        require(button(content,"📖").performClick(),"Open guide");
                        AlertDialog guide=((MainActivity)activity).currentWorksheetDialog();
                        CheckBox reader=checkbox(guide.getWindow().getDecorView(),activity.getString(R.string.guide_firefox));
                        require(reader!=null&&reader.isChecked(),"Firefox default on every opening");
                        reader.performClick();
                        require(!reader.isChecked(),"Temporary reader opt-out");
                        guide.dismiss();
                    }
                    RestorePicker picker=new RestorePicker(activity,labels,1);
                    android.widget.Button apply=new android.widget.Button(activity);
                    picker.bind(apply);
                    require(!apply.isEnabled()&&!picker.toggle.isEnabled(),"No automatic partial restore");
                    picker.rows.get(1).performClick();
                    require(apply.isEnabled()&&!picker.rows.get(0).isEnabled(),"Capacity limit");
                    require(picker.selection(sample).audits.equals(java.util.Collections.singletonList("second")),"Restore by index");
                    picker.toggle.performClick();
                    require(!apply.isEnabled()&&picker.rows.get(0).isEnabled(),"Clear selection");
                    RestorePicker full=new RestorePicker(activity,labels,0);
                    full.prefs.performClick();
                    require(full.valid()&&full.selection(sample).audits.isEmpty(),"Preferences only");
                    RestorePicker all=new RestorePicker(activity,labels,2);
                    require(all.selection(sample).audits.equals(sample.audits)&&!all.prefs.isChecked(),"Default restore");
                    all.toggle.performClick();
                    require(!all.valid(),"No empty restore");
                    all.toggle.performClick();
                    require(all.selection(sample).audits.equals(sample.audits),"Select all");
                    android.net.ConnectivityManager manager=activity.getSystemService(android.net.ConnectivityManager.class);
                    if(manager!=null&&manager.getActiveNetwork()==null){
                        Button refresh=button(content,activity.getString(R.string.feed_refresh));
                        if(refresh==null||!refresh.performClick())throw new AssertionError("Offline manual refresh");
                        if(!containsText(content,activity.getString(R.string.feed_offline))
                                ||containsText(content,activity.getString(R.string.feed_running)))throw new AssertionError("Offline status");
                        offlineChecked=true;
                    }
                    String mode=activity.getString(R.string.audit_mode)+": "+activity.getString(auto?R.string.guidance_auto:R.string.guidance_manual);
                    Button start=button(content,activity.getString(R.string.auto_start));
                    if(button(content,mode)==null||start==null||start.getVisibility()!=(auto?View.VISIBLE:View.GONE))throw new AssertionError("Audit mode");
                    int[] actions=new int[2];
                    checkFieldActions(content,actions);
                    if(actions[0]<42||actions[1]<42)throw new AssertionError("Missing contextual actions");
                    if(checkedFields(content)<3)throw new AssertionError("Missing worksheet fields");
                    if("ar".equals(code)&&activity.getResources().getConfiguration().getLayoutDirection()!=View.LAYOUT_DIRECTION_RTL)throw new AssertionError("RTL");
                }catch(Throwable failure){error.set(failure);}
            });
            if(error.get()!=null)throw new AssertionError("Activity check",error.get());
        }finally{runOnMainSync(activity::finish);waitForIdleSync();}
    }
}
