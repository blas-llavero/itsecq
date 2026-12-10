// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.pdf.PdfRenderer;
import android.os.Bundle;
import android.os.LocaleList;
import android.os.ParcelFileDescriptor;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import org.json.JSONObject;

/** Native Android smoke checks for a disposable CI installation only. */
public final class SmokeInstrumentation extends Instrumentation {
    private static final String[] LANGUAGES={"en","ca","es","fr","de","pt","it","zh","hi","ar"};
    private String stage="initialization";
    private boolean isolated;
    @Override public void onCreate(Bundle args){
        super.onCreate(args);
        isolated=args!=null&&"true".equals(args.getString("isolatedFixture"));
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
            require(vault.list().isEmpty(),"Empty fixture vault required");
            SharedPreferences settings=ctx.getSharedPreferences("settings",Context.MODE_PRIVATE);
            require(settings.getAll().isEmpty()&&ctx.getSharedPreferences("chatgpt_private",Context.MODE_PRIVATE).getAll().isEmpty()
                &&ctx.getSharedPreferences("archive_folder",Context.MODE_PRIVATE).getAll().isEmpty(),"Fresh installation required");
            stage="localized-resources";resources(ctx);
            stage="keystore-vault";storage(vault);
            stage="multi-slot-recovery";multiSlot(vault);
            stage="portable-backups";portable();
            stage="platform-json";
            require(SourcePayload.parseObject("{\"sample\":\"Català 中文 العربية\"}",512).getString("sample").contains("中文"),"JSON Unicode");
            try{SourcePayload.parseObject("{} {}",32);throw new AssertionError("Trailing data");}catch(IOException|org.json.JSONException expected){}
            stage="pdf-renderer";pdf(ctx);
            try{
                for(String code:new String[]{"en","ca","ar"}){
                    stage="activity-"+code;
                    require(settings.edit().putString("language",code).putBoolean("automatic_mode","ca".equals(code)).commit(),"Preferences");
                    launch(ctx,code,"ca".equals(code));
                }
            }finally{settings.edit().remove("language").remove("automatic_mode").commit();}
            result.putString("smoke","ITSECQ_SMOKE_PASS");
            result.putString("coverage","resources-10;activity-3;keystore;multi-slot;portable;bundle;json;pdf");
            finish(Activity.RESULT_OK,result);
        }catch(Throwable failure){
            result.putString("smoke","ITSECQ_SMOKE_FAIL");
            result.putString("stage",stage);
            result.putString("failureType",failure.getClass().getSimpleName());
            finish(Activity.RESULT_CANCELED,result);
        }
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
            for(int key:new int[]{R.string.settings,R.string.audit_mode,R.string.vault_save,R.string.bundle_export,R.string.evolution_title})
                require(!localized.getString(key).trim().isEmpty(),"Resource");
            settingsLabels.add(localized.getString(R.string.settings));
        }
        require(settingsLabels.size()>=7,"Localization coverage");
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
            vault.saveMany(Arrays.asList(a,b));
            require(vault.list().size()==3,"Additive restore");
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
                    for(int key:new int[]{R.string.settings,R.string.vault_save,R.string.recovery_title,R.string.bundle_export,R.string.bundle_import,R.string.evolution_title})
                        if(button(content,activity.getString(key))==null)throw new AssertionError("Missing action");
                    String mode=activity.getString(R.string.audit_mode)+": "+activity.getString(auto?R.string.guidance_auto:R.string.guidance_manual);
                    Button start=button(content,activity.getString(R.string.auto_start));
                    if(button(content,mode)==null||start==null||start.getVisibility()!=(auto?View.VISIBLE:View.GONE))throw new AssertionError("Audit mode");
                    if(checkedFields(content)<3)throw new AssertionError("Missing worksheet fields");
                    if("ar".equals(code)&&activity.getResources().getConfiguration().getLayoutDirection()!=View.LAYOUT_DIRECTION_RTL)throw new AssertionError("RTL");
                }catch(Throwable failure){error.set(failure);}
            });
            if(error.get()!=null)throw new AssertionError("Activity check",error.get());
        }finally{runOnMainSync(activity::finish);waitForIdleSync();}
    }
}
