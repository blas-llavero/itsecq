// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

import android.app.Activity;
import android.app.Instrumentation;
import android.app.UiAutomation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.pdf.PdfRenderer;
import android.os.Bundle;
import android.os.LocaleList;
import android.os.ParcelFileDescriptor;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.CheckBox;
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
                stage="interactive-fixture";
                require(settings.edit().putString("language","en").putBoolean("automatic_mode",false).commit(),"Interactive preferences");
                interactive(ctx,vault);
            }finally{settings.edit().remove("language").remove("automatic_mode").commit();}
            result.putString("smoke","ITSECQ_SMOKE_PASS");
            result.putString("coverage","resources-10;activity-3;keystore;multi-slot;portable;bundle;json;pdf;ui-mode;scope-guard;ui-save-load;ui-reset");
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
    // Only inspect accessibility nodes from the disposable target app. No
    // screenshots, external apps, hidden APIs or real audit actions.
    private void dialogNode(String label,boolean prefix,boolean click)throws Exception{
        UiAutomation automation=getUiAutomation();
        android.accessibilityservice.AccessibilityServiceInfo info=automation.getServiceInfo();
        info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;
        automation.setServiceInfo(info);
        long deadline=android.os.SystemClock.elapsedRealtime()+12000;
        while(android.os.SystemClock.elapsedRealtime()<deadline){
            AccessibilityNodeInfo root=null;
            List<android.view.accessibility.AccessibilityWindowInfo> windows=automation.getWindows();
            try{
                for(android.view.accessibility.AccessibilityWindowInfo window:windows){
                    if(window.getType()!=android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION)continue;
                    AccessibilityNodeInfo candidate=window.getRoot();
                    if(candidate==null)continue;
                    if(candidate.getPackageName()!=null&&getTargetContext().getPackageName().contentEquals(candidate.getPackageName())){
                        List<AccessibilityNodeInfo> matches=candidate.findAccessibilityNodeInfosByText(label);
                        boolean matched=!matches.isEmpty();
                        for(AccessibilityNodeInfo match:matches)match.recycle();
                        if(matched){root=candidate;break;}
                    }
                    candidate.recycle();
                }
            }finally{for(android.view.accessibility.AccessibilityWindowInfo window:windows)window.recycle();}
            if(root==null)root=automation.getRootInActiveWindow();
            if(root!=null){
                try{
                    if(root.getPackageName()!=null&&getTargetContext().getPackageName().contentEquals(root.getPackageName())){
                        List<AccessibilityNodeInfo> nodes=root.findAccessibilityNodeInfosByText(label);
                        try{
                            for(AccessibilityNodeInfo node:nodes){
                                CharSequence value=node.getText();
                                if(value==null||!node.isVisibleToUser())continue;
                                String text=value.toString();
                                if(!(prefix?text.startsWith(label):text.equalsIgnoreCase(label)))continue;
                                if(!click)return;
                                AccessibilityNodeInfo parent=node;
                                for(int i=0;i<4&&parent!=null;i++){
                                    if(parent.isClickable()&&parent.isEnabled()&&parent.performAction(AccessibilityNodeInfo.ACTION_CLICK)){
                                        if(parent!=node)parent.recycle();
                                        waitForIdleSync();return;
                                    }
                                    AccessibilityNodeInfo next=parent.getParent();
                                    if(parent!=node)parent.recycle();
                                    parent=next;
                                }
                                if(parent!=null&&parent!=node)parent.recycle();
                            }
                        }finally{for(AccessibilityNodeInfo node:nodes)node.recycle();}
                    }
                }finally{root.recycle();}
            }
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
            dialogNode(a.getString(R.string.guidance_auto),false,true);
            verifyMode(a,true);
            stage="ui-unauthorized-start";
            press(a,a.getString(R.string.auto_start));
            dialogNode(a.getString(R.string.corr_scope),false,false);
            dialogNode(a.getString(android.R.string.ok),false,true);
            require(vault.list().isEmpty(),"No unauthorized saved audit");
            stage="ui-mode-manual";
            press(a,modeLabel(a,true));
            dialogNode(a.getString(R.string.guidance_manual),false,true);
            verifyMode(a,false);
            stage="ui-synthetic-fields";
            final String company="CI synthetic interactive",scope="CI test scope",domain="example.invalid";
            mainCheck(()->{
                requiredField(a,R.string.company).setText(company);
                requiredField(a,R.string.enterprise_scope).setText(scope);
                requiredField(a,R.string.domain).setText(domain);
                // Consent flags are set only for a local save/load test.
                // No domain check or network audit is started.
                requiredCheck(a,R.string.enterprise_authorization).setChecked(true);
                requiredCheck(a,R.string.permission).setChecked(true);
            });
            stage="ui-reset-cancel";
            press(a,a.getString(R.string.audit_new));
            dialogNode(a.getString(R.string.audit_new_confirm),false,false);
            dialogNode(a.getString(android.R.string.cancel),false,true);
            mainCheck(()->require(company.contentEquals(requiredField(a,R.string.company).getText()),"Cancel preserves worksheet"));
            stage="ui-save-new";
            press(a,a.getString(R.string.vault_save));
            dialogNode(a.getString(R.string.audit_save_new),false,true);
            dialogNode(a.getString(R.string.vault_done),true,false);
            dialogNode(a.getString(android.R.string.ok),false,true);
            List<AuditVault.Slot> saved=vault.list();
            require(saved.size()==1&&saved.get(0).readable,"One saved worksheet");
            JSONObject json=SourcePayload.parseObject(vault.read(saved.get(0)),AuditVault.MAX);
            require(company.equals(json.getString("company"))&&scope.equals(json.getString("scope"))&&domain.equals(json.getString("domain")),"Saved worksheet");
            require(!json.has("authorized")&&!json.has("scopeAuthorized"),"No saved consent flags");
            stage="ui-reset-confirm";
            press(a,a.getString(R.string.audit_new));
            dialogNode(a.getString(R.string.audit_new),false,true);
            mainCheck(()->{
                require(requiredField(a,R.string.company).getText().length()==0,"Company reset");
                require(requiredField(a,R.string.enterprise_scope).getText().length()==0,"Scope reset");
                require(!requiredCheck(a,R.string.enterprise_authorization).isChecked(),"Scope consent reset");
                require(!requiredCheck(a,R.string.permission).isChecked(),"Domain consent reset");
            });
            require(vault.list().size()==1,"Reset preserves saved audit");
            stage="ui-load-confirm";
            press(a,a.getString(R.string.vault_load));
            dialogNode(company,true,true);
            dialogNode(a.getString(R.string.vault_load_confirm),true,false);
            dialogNode(a.getString(R.string.language_apply),false,true);
            dialogNode(a.getString(R.string.vault_done),false,false);
            dialogNode(a.getString(android.R.string.ok),false,true);
            mainCheck(()->{
                require(company.contentEquals(requiredField(a,R.string.company).getText()),"Restored company");
                require(scope.contentEquals(requiredField(a,R.string.enterprise_scope).getText()),"Restored scope");
                require(domain.contentEquals(requiredField(a,R.string.domain).getText()),"Restored domain");
                require(!requiredCheck(a,R.string.enterprise_authorization).isChecked(),"Scope requires renewed consent");
                require(!requiredCheck(a,R.string.permission).isChecked(),"Domain requires renewed consent");
            });
        }finally{
            runOnMainSync(a::finish);waitForIdleSync();
            for(AuditVault.Slot row:vault.list())vault.remove(row);
        }
        require(vault.list().isEmpty(),"Interactive cleanup");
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
