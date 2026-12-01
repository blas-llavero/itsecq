// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.Context;
import android.content.res.Configuration;
import android.os.LocaleList;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.WindowInsets;
import android.widget.*;
import javax.net.ssl.HttpsURLConnection;
import java.net.IDN;
import java.net.URL;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Local preliminary worksheet with a single explicitly authorized HTTPS observation. */
public final class MainActivity extends Activity {
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private LinearLayout content;
    private EditText company, domain;
    private CheckBox permission;
    private TextView result, summary;
    private Button check;
    private Spinner[] statuses;
    private EditText[] evidence;
    private String[] controls, stateLabels, assetCategories;
    private EditText[] assetNotes;
    private Spinner[] assetStates;
    private String[] assetStateLabels;
    private EditText scope;
    private CheckBox scopeAuthorized;
    private String observation = "";
    private int revision = 0;
    private static final class Asset {
        final String id=java.util.UUID.randomUUID().toString();
        final String company,scope;
        String name="",product="",version="",owner="";
        int category,criticality;
        Asset(String c,String s){company=c;scope=s;}
    }
    private java.util.ArrayList<Asset> records=new java.util.ArrayList<>();
    private TextView recordSummary;
    private String[] criticalities, remediationStates;
    private java.util.ArrayList<Asset> scopedRecords(){
        java.util.ArrayList<Asset> list=new java.util.ArrayList<>();
        if(validScope())for(Asset a:records)if(sameScope(a.company,a.scope))list.add(a);
        return list;
    }
    private void updateRecords(){if(recordSummary!=null)recordSummary.setText(getString(R.string.record_count,scopedRecords().size()));}
    private Spinner formSpinner(LinearLayout panel,int label,String[] values,int selection){
        TextView heading=new TextView(this);heading.setText(label);panel.addView(heading);
        Spinner s=new Spinner(this);s.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,values));
        s.setSelection(Math.max(0,selection));s.setContentDescription(t(label));panel.addView(s);return s;
    }
    private EditText formField(LinearLayout panel,int label,String initial,int max){
        TextView heading=new TextView(this);heading.setText(label);panel.addView(heading);
        EditText e=new EditText(this);e.setSaveEnabled(false);e.setSingleLine(true);e.setHint(label);e.setContentDescription(t(label));
        e.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(max)});e.setText(initial);panel.addView(e);return e;
    }
    private void manageRecords(){
        if(!validScope()){info(R.string.record_title,t(R.string.import_auth));return;}
        java.util.ArrayList<Asset> list=scopedRecords();
        String[] items=new String[list.size()+1];items[0]=t(R.string.record_add);
        for(int i=0;i<list.size();i++){Asset a=list.get(i);items[i+1]=a.name+" · "+assetCategories[a.category]+" · "+criticalities[a.criticality];}
        new AlertDialog.Builder(this).setTitle(R.string.record_title).setItems(items,(d,i)->{if(i==0)editRecord(null);else editRecord(list.get(i-1));})
            .setNegativeButton(android.R.string.cancel,null).show();
    }
    private void editRecord(Asset existing){
        if(!validScope())return;
        if(existing==null&&records.size()>=100){info(R.string.record_title,t(R.string.record_limit));return;}
        Asset a=existing==null?new Asset(company.getText().toString(),scope.getText().toString()):existing;
        if(!sameScope(a.company,a.scope))return;
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(18),dp(10),dp(18),dp(10));
        EditText name=formField(panel,R.string.record_name,a.name,100);
        Spinner category=formSpinner(panel,R.string.record_category,assetCategories,a.category);
        EditText product=formField(panel,R.string.record_product,a.product,100);
        EditText version=formField(panel,R.string.record_version,a.version,80);
        EditText owner=formField(panel,R.string.record_owner,a.owner,100);
        Spinner critical=formSpinner(panel,R.string.record_criticality,criticalities,a.criticality);
        ScrollView scroll=new ScrollView(this);scroll.addView(panel);
        AlertDialog.Builder builder=new AlertDialog.Builder(this).setTitle(R.string.record_title).setView(scroll).setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.language_apply,null);
        if(existing!=null)builder.setNeutralButton(R.string.record_delete,(d,w)->{
            if(!sameScope(a.company,a.scope))return;
            if(imported!=null)for(EvidenceImport.Finding f:imported.findings)if(a.id.equals(f.assetId)){info(R.string.record_title,t(R.string.record_linked));return;}
            new AlertDialog.Builder(this).setMessage(R.string.record_delete_confirm).setNegativeButton(android.R.string.cancel,null)
                .setPositiveButton(R.string.language_apply,(x,y)->{if(sameScope(a.company,a.scope)){records.remove(a);updateRecords();}}).show();
        });
        AlertDialog dialog=builder.create();dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            if(!sameScope(a.company,a.scope)){dialog.dismiss();return;}
            String key=name.getText().toString().trim();
            if(key.isEmpty()){name.setError(t(R.string.record_name));return;}
            for(Asset other:scopedRecords())if(other!=a&&other.name.equalsIgnoreCase(key)){name.setError(t(R.string.record_duplicate));return;}
            a.name=key;a.category=category.getSelectedItemPosition();a.product=product.getText().toString().trim();a.version=version.getText().toString().trim();
            a.owner=owner.getText().toString().trim();a.criticality=critical.getSelectedItemPosition();
            if(existing==null)records.add(a);updateRecords();dialog.dismiss();
        });
    }
    private String linkedName(String id){
        for(Asset a:scopedRecords())if(a.id.equals(id))return a.name;
        return t(R.string.record_unlinked);
    }
    private void appendRecords(StringBuilder report){
        report.append("\n").append(t(R.string.record_title)).append("\n").append(getString(R.string.record_count,scopedRecords().size())).append("\n");
        for(Asset a:scopedRecords())report.append(a.name).append(" | ").append(assetCategories[a.category]).append(" | ").append(criticalities[a.criticality]).append("\n")
            .append(t(R.string.record_product)).append(": ").append(a.product).append(" | ").append(t(R.string.record_version)).append(": ").append(a.version).append(" | ").append(t(R.string.record_owner)).append(": ").append(a.owner).append("\n");
    }
    private static final int PICK_EVIDENCE=410;
    private final ExecutorService evidenceExecutor=Executors.newSingleThreadExecutor();
    private EvidenceImport.Batch imported;
    private String importedCompany="",importedScope="";
    private TextView importedSummary;
    private boolean importing=false;
    private int scopeRevision=0;
    private String[] severityLabels, reviewLabels;
    private void refreshEvidence(){
        if(importedSummary==null)return;
        if(imported==null){importedSummary.setText(R.string.import_empty);return;}
        int reviewed=0;for(EvidenceImport.Finding f:imported.findings)if(f.review!=0)reviewed++;
        importedSummary.setText(getString(R.string.import_summary,imported.findings.size(),reviewed)+"\n"+imported.format+" · "+imported.source);
    }
    private boolean validScope(){return scopeAuthorized.isChecked()&&!scope.getText().toString().trim().isEmpty()&&!company.getText().toString().trim().isEmpty();}
    private boolean sameScope(String c,String s){return validScope()&&c.equals(company.getText().toString())&&s.equals(scope.getText().toString());}
    private void chooseEvidence(){
        if(importing)return;
        if(!validScope()){info(R.string.import_title,t(R.string.import_auth));return;}
        new AlertDialog.Builder(this).setTitle(R.string.import_title).setMessage(R.string.import_notice)
            .setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.language_apply,(d,w)->{
                try{
                    Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                        .putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"application/json","application/sarif+json","text/plain","application/octet-stream"});
                    startActivityForResult(i,PICK_EVIDENCE);
                }catch(Exception e){info(R.string.import_title,t(R.string.import_error));}
            }).show();
    }
    @Override protected void onActivityResult(int request,int resultCode,Intent data){
        super.onActivityResult(request,resultCode,data);
        if(request!=PICK_EVIDENCE||resultCode!=RESULT_OK||data==null||data.getData()==null||importing)return;
        if(!validScope()){info(R.string.import_title,t(R.string.import_auth));return;}
        Uri uri=data.getData();String c=company.getText().toString(),s=scope.getText().toString();
        int expected=scopeRevision;importing=true;
        evidenceExecutor.execute(()->{
            try(java.io.InputStream in=getContentResolver().openInputStream(uri)){
                if(in==null)throw new java.io.IOException();
                EvidenceImport.Batch batch=EvidenceImport.parse(in);
                runOnUiThread(()->{
                    if(!alive())return;importing=false;
                    if(expected!=scopeRevision||!sameScope(c,s)){info(R.string.import_title,t(R.string.import_auth));return;}
                    String message=getString(R.string.import_summary,batch.findings.size(),0)+"\n"+batch.format+" · "+batch.source+"\nSHA-256: "+batch.sha256+"\n\n"+t(R.string.import_replace);
                    new AlertDialog.Builder(this).setTitle(R.string.import_title).setMessage(message).setNegativeButton(android.R.string.cancel,null)
                        .setPositiveButton(R.string.language_apply,(d,w)->{
                            if(expected!=scopeRevision||!sameScope(c,s)){info(R.string.import_title,t(R.string.import_auth));return;}
                            imported=batch;importedCompany=c;importedScope=s;refreshEvidence();
                        }).show();
                });
            }catch(Exception e){runOnUiThread(()->{if(alive()){importing=false;info(R.string.import_title,t(R.string.import_error));}});}
        });
    }
    private void clearEvidence(){
        if(imported==null)return;
        new AlertDialog.Builder(this).setTitle(R.string.import_clear).setMessage(R.string.import_clear_confirm)
            .setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.language_apply,(d,w)->{imported=null;importedCompany="";importedScope="";refreshEvidence();}).show();
    }
    private void reviewEvidence(){
        if(imported==null||imported.findings.isEmpty()){info(R.string.import_title,t(R.string.import_empty));return;}
        if(!sameScope(importedCompany,importedScope)){info(R.string.import_title,t(R.string.import_scope_mismatch));return;}
        java.util.List<EvidenceImport.Finding> rows=new java.util.ArrayList<>(imported.findings);
        rows.sort(java.util.Comparator.comparingInt(f->f.severity==0?6:f.severity));
        String[] items=new String[rows.size()];
        for(int i=0;i<rows.size();i++){EvidenceImport.Finding f=rows.get(i);items[i]=severityLabels[f.severity]+" · "+reviewLabels[f.review]+"\n"+f.title;}
        new AlertDialog.Builder(this).setTitle(R.string.import_review).setItems(items,(d,i)->reviewFinding(rows.get(i))).setNegativeButton(android.R.string.cancel,null).show();
    }
    private void reviewFinding(EvidenceImport.Finding f){
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(18),dp(10),dp(18),dp(10));
        TextView details=new TextView(this);details.setText(f.title+"\n"+f.asset+"\n"+f.reference+"\n"+t(R.string.import_source_severity)+": "+f.sourceSeverity);panel.addView(details);
        TextView a=new TextView(this);a.setText(R.string.import_severity);panel.addView(a);
        Spinner sev=new Spinner(this);ArrayAdapter<String> sa=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,severityLabels);sev.setAdapter(sa);sev.setSelection(f.severity);sev.setContentDescription(t(R.string.import_severity));panel.addView(sev);
        TextView b=new TextView(this);b.setText(R.string.import_review_status);panel.addView(b);
        Spinner status=new Spinner(this);ArrayAdapter<String> sb=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,reviewLabels);status.setAdapter(sb);status.setSelection(f.review);status.setContentDescription(t(R.string.import_review_status));panel.addView(status);
        java.util.ArrayList<Asset> assets=scopedRecords();
        String[] choices=new String[assets.size()+1];choices[0]=t(R.string.record_unlinked);int selected=0,exact=0;
        for(int i=0;i<assets.size();i++){Asset asset=assets.get(i);choices[i+1]=asset.name;if(asset.id.equals(f.assetId))selected=i+1;if(!f.asset.isEmpty()&&asset.name.equalsIgnoreCase(f.asset))exact=i+1;}
        if(f.assetId.isEmpty()&&selected==0)selected=exact;
        Spinner link=formSpinner(panel,R.string.record_link,choices,selected);
        EditText action=formField(panel,R.string.fix_action,f.action,300);
        EditText responsible=formField(panel,R.string.record_owner,f.responsible,100);
        EditText due=formField(panel,R.string.fix_due,f.due,10);
        Spinner progress=formSpinner(panel,R.string.fix_state,remediationStates,f.remediation);
        EditText retest=formField(panel,R.string.fix_retest,f.retest,300);
        ScrollView scroll=new ScrollView(this);scroll.addView(panel);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(R.string.import_review).setView(scroll).setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.language_apply,null).create();dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            if(!sameScope(importedCompany,importedScope)){dialog.dismiss();return;}
            String date=due.getText().toString().trim();
            if(!date.isEmpty()){try{if(!date.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}"))throw new IllegalArgumentException();java.time.LocalDate.parse(date);}catch(Exception ex){due.setError(t(R.string.fix_due));return;}}
            int next=progress.getSelectedItemPosition();
            if(next==3&&(status.getSelectedItemPosition()!=2||retest.getText().toString().trim().isEmpty())){retest.setError(t(R.string.fix_close_rule));return;}
            f.severity=sev.getSelectedItemPosition();f.review=status.getSelectedItemPosition();
            f.assetId=link.getSelectedItemPosition()==0?"":assets.get(link.getSelectedItemPosition()-1).id;
            f.action=action.getText().toString().trim();f.responsible=responsible.getText().toString().trim();f.due=date;
            f.remediation=next;f.retest=retest.getText().toString().trim();refreshEvidence();dialog.dismiss();
        });
    }
    private void appendEvidence(StringBuilder report){
        if(imported==null)return;
        report.append("\n").append(t(R.string.import_title)).append("\n");
        if(!sameScope(importedCompany,importedScope)){report.append(t(R.string.import_scope_mismatch)).append("\n");return;}
        report.append(t(R.string.import_notice)).append("\n").append(imported.format).append(" / ").append(imported.source).append("\nSHA-256: ").append(imported.sha256).append("\n");
        java.util.List<EvidenceImport.Finding> rows=new java.util.ArrayList<>(imported.findings);
        rows.sort(java.util.Comparator.comparingInt(f->f.severity==0?6:f.severity));
        for(EvidenceImport.Finding f:rows){
            report.append(severityLabels[f.severity]).append(" | ").append(reviewLabels[f.review]).append(" | ").append(f.title).append("\n").append(f.asset).append(" | ").append(f.reference).append(" | ").append(t(R.string.import_source_severity)).append(": ").append(f.sourceSeverity).append("\n");
            report.append(t(R.string.record_link)).append(": ").append(linkedName(f.assetId)).append("\n").append(t(R.string.fix_state)).append(": ").append(remediationStates[f.remediation]).append("\n")
                .append(t(R.string.fix_action)).append(": ").append(f.action).append("\n").append(t(R.string.record_owner)).append(": ").append(f.responsible).append("\n")
                .append(t(R.string.fix_due)).append(": ").append(f.due).append("\n").append(t(R.string.fix_retest)).append(": ").append(f.retest).append("\n");
        }
    }
    private ChatGptClient ai;
    private final ExecutorService aiExecutor=Executors.newSingleThreadExecutor();
    private boolean aiBusy=false;
    private java.util.List<ChatGptClient.Model> aiModels=new java.util.ArrayList<>();
    private boolean alive(){return !isFinishing()&&!isDestroyed();}
    private void info(int title,String message){if(alive())new AlertDialog.Builder(this).setTitle(title).setMessage(message).setPositiveButton(android.R.string.ok,null).show();}
    private AlertDialog aiDialog;
    private TextView aiStatus;
    private Spinner aiModel;
    private Button aiLoginButton, aiRefreshButton, aiLogoutButton;
    private boolean updatingModel;
    private void settings(){
        final String current=preference(this);
        String[] labels=LANGUAGE_NAMES.clone();labels[0]=t(R.string.language_auto);
        int selected=0;for(int i=0;i<LANGUAGE_CODES.length;i++)if(LANGUAGE_CODES[i].equals(current))selected=i;
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(18),dp(10),dp(18),dp(10));
        Spinner language=formSpinner(panel,R.string.language_settings,labels,selected);
        Button aiButton=new Button(this);aiButton.setAllCaps(false);aiButton.setText(R.string.ai_settings);panel.addView(aiButton);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(R.string.settings).setView(panel).setNegativeButton(android.R.string.cancel,null)
            .setPositiveButton(R.string.language_apply,(d,w)->{
                String next=LANGUAGE_CODES[language.getSelectedItemPosition()];
                if(!next.equals(current)){
                    getSharedPreferences("settings",MODE_PRIVATE).edit().putString("language",next).apply();recreate();
                }
            }).create();
        aiButton.setOnClickListener(v->{dialog.dismiss();aiSettings();});dialog.show();
    }
    private String modelPreference(){return getSharedPreferences("settings",MODE_PRIVATE).getString("ai_model","auto");}
    private Button aiButton(LinearLayout panel,int label,View.OnClickListener action){
        Button b=new Button(this);b.setAllCaps(false);b.setText(label);b.setOnClickListener(action);panel.addView(b);return b;
    }
    private void renderAi(){
        if(aiDialog==null||!aiDialog.isShowing())return;
        aiStatus.setText(aiBusy?t(R.string.ai_busy):ai.permitted()?t(R.string.ai_connected)+" "+ai.account():ai.signedIn()?t(R.string.ai_no_permission):t(R.string.ai_disconnected));
        boolean connected=ai.permitted();
        aiLoginButton.setEnabled(!aiBusy);
        aiRefreshButton.setEnabled(!aiBusy&&connected);
        aiLogoutButton.setEnabled(!aiBusy&&ai.signedIn());
        aiModel.setEnabled(!aiBusy&&connected&&!aiModels.isEmpty());
        updatingModel=true;
        ChatGptClient.Model latest=ChatGptClient.latest(aiModels);
        String[] names=new String[aiModels.size()+1];names[0]=t(R.string.ai_auto)+(latest==null?"":" — "+latest.name);
        int selection=0;
        for(int i=0;i<aiModels.size();i++){names[i+1]=aiModels.get(i).name;if(aiModels.get(i).id.equals(modelPreference()))selection=i+1;}
        aiModel.setOnItemSelectedListener(null);
        aiModel.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,names));
        aiModel.setSelection(selection,false);updatingModel=false;
        aiModel.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onItemSelected(AdapterView<?> p,View v,int pos,long id){
                if(!updatingModel&&aiModel.isEnabled()&&pos==aiModel.getSelectedItemPosition()&&pos>=0&&pos<=aiModels.size()){
                    getSharedPreferences("settings",MODE_PRIVATE).edit().putString("ai_model",pos==0?"auto":aiModels.get(pos-1).id).apply();
                }
            }
            public void onNothingSelected(AdapterView<?> p){}
        });
    }
    private void aiSettings(){
        if(aiDialog!=null&&aiDialog.isShowing())return;
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(18),dp(10),dp(18),dp(10));
        aiStatus=new TextView(this);panel.addView(aiStatus);
        aiLoginButton=aiButton(panel,R.string.ai_login,v->loginAi());
        aiModel=formSpinner(panel,R.string.ai_model,new String[]{t(R.string.ai_auto)},0);
        aiRefreshButton=aiButton(panel,R.string.ai_refresh,v->loadModels(false));
        aiLogoutButton=aiButton(panel,R.string.ai_logout,v->logoutAi());
        aiButton(panel,R.string.ai_usage,v->openBrowser(Uri.parse("https://chatgpt.com/#settings/Usage")));
        TextView plan=new TextView(this);plan.setText(R.string.ai_plan);panel.addView(plan);
        ScrollView scroll=new ScrollView(this);scroll.addView(panel);
        aiDialog=new AlertDialog.Builder(this).setTitle(R.string.ai_settings).setView(scroll).setPositiveButton(android.R.string.ok,null).create();
        aiDialog.setOnDismissListener(d->{aiDialog=null;});
        aiDialog.show();renderAi();
        if(ai.permitted()&&!aiBusy)loadModels(false);
    }
    private void openBrowser(Uri uri){try{startActivity(new Intent(Intent.ACTION_VIEW,uri));}catch(Exception e){ai.cancelSignIn();info(R.string.ai_settings,t(R.string.ai_error));}}
    private String aiError(Exception e){
        return t(R.string.ai_error)+"\n"+ChatGptClient.diagnostic(e);
    }
    private void loginAi(){
        if(aiBusy)return;
        aiBusy=true;renderAi();
        ai.prepareSignIn();
        AlertDialog waiting=new AlertDialog.Builder(this).setTitle(R.string.ai_login).setMessage(R.string.ai_browser).setNegativeButton(android.R.string.cancel,(d,w)->ai.cancelSignIn()).create();
        waiting.setOnCancelListener(d->ai.cancelSignIn());waiting.show();
        aiExecutor.execute(()->{
            Exception failure=null;
            try{ai.signIn(uri->runOnUiThread(()->{if(alive()&&waiting.isShowing())openBrowser(uri);else ai.cancelSignIn();}));}catch(Exception e){failure=e;}
            final Exception error=failure;runOnUiThread(()->{if(!alive())return;waiting.dismiss();aiBusy=false;aiModels.clear();renderAi();
                if(error!=null){if(!ai.wasCancelled())info(R.string.ai_settings,aiError(error));}
                else if(ai.permitted())loadModels(false);
                else info(R.string.ai_settings,t(R.string.ai_no_permission));
            });
        });
    }
    private void loadModels(boolean ignored){
        if(aiBusy)return;
        if(!ai.permitted()){info(R.string.ai_settings,t(R.string.ai_no_permission));return;}
        aiBusy=true;renderAi();aiExecutor.execute(()->{
            try{java.util.List<ChatGptClient.Model> list=ai.models();runOnUiThread(()->{if(!alive())return;aiBusy=false;aiModels=list;
                if(!"auto".equals(modelPreference())&&list.stream().noneMatch(m->m.id.equals(modelPreference())))getSharedPreferences("settings",MODE_PRIVATE).edit().putString("ai_model","auto").apply();
                renderAi();if(list.isEmpty())info(R.string.ai_model,t(R.string.ai_no_models));
            });}catch(Exception e){runOnUiThread(()->{if(alive()){aiBusy=false;aiModels.clear();renderAi();info(R.string.ai_settings,aiError(e));}});}
        });
    }
    private void logoutAi(){
        if(aiBusy)return;aiBusy=true;renderAi();
        aiExecutor.execute(()->{boolean ok=false;try{ok=ai.signOut();}catch(Exception ignored){}final boolean revoked=ok;
            runOnUiThread(()->{if(alive()){aiBusy=false;aiModels.clear();renderAi();if(!revoked)info(R.string.ai_settings,t(R.string.ai_logout_warning));}});});
    }
    private void draftAi(){
        if(aiBusy){info(R.string.ai_settings,t(R.string.ai_busy));return;}
        if(!ai.permitted()){aiSettings();return;}
        new AlertDialog.Builder(this).setTitle(R.string.ai_draft).setMessage(R.string.ai_consent)
            .setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.language_apply,(d,w)->{
                StringBuilder prompt=new StringBuilder("Respond in language "+effectiveLanguage+". Produce a generic defensive enterprise IT infrastructure and data engineering cybersecurity audit worksheet: for each numbered control give evidence to collect, verification criteria and remediation recommendations. No company-specific conclusions, invented findings, compliance scores, or claims of verified controls. Controls:\n");
                for(int i=0;i<controls.length;i++)prompt.append(i+1).append(". ").append(controls[i]).append("\n");
                aiBusy=true;aiExecutor.execute(()->{try{
                    java.util.List<ChatGptClient.Model> list=ai.models();
                    String pref=modelPreference();ChatGptClient.Model model=null;
                    for(ChatGptClient.Model m:list)if(m.id.equals(pref))model=m;
                    if(model==null)model=ChatGptClient.latest(list);
                    if(model==null)throw new IllegalStateException();
                    String output=ai.suggest(model.id,prompt.toString());String name=model.name;
                    runOnUiThread(()->{if(alive()){aiBusy=false;aiModels=list;showDraft(name,output);}});
                }catch(Exception e){runOnUiThread(()->{if(alive()){aiBusy=false;renderAi();info(R.string.ai_settings,aiError(e));}});}});
            }).show();
    }
    private void showDraft(String name,String output){
        new AlertDialog.Builder(this).setTitle(t(R.string.ai_draft)+" — "+name).setMessage(output)
            .setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.share,(d,w)->{
                Intent i=new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,output);startActivity(Intent.createChooser(i,t(R.string.share)));
            }).show();
    }
    private static final String[] LANGUAGE_CODES = {"auto","en","ca","es","fr","de","pt","it","zh","hi","ar"};
    private static final String[] LANGUAGE_NAMES = {"", "English","Català","Español","Français","Deutsch","Português","Italiano","简体中文","हिन्दी","العربية"};
    private String effectiveLanguage = "en";
    private static final class Worksheet {
        String company, domain, language, observation;
        String[] notes, assetNotes;
        int[] states, assetStates;
        String scope;
        EvidenceImport.Batch imported;
        String importedCompany, importedScope;
        java.util.ArrayList<Asset> records;
        boolean scopeAuthorized;
        boolean authorized, checking, needsRecheck;
    }
    private static boolean supported(String code){
        for(int i=1;i<LANGUAGE_CODES.length;i++) if(LANGUAGE_CODES[i].equals(code))return true;
        return false;
    }
    private static String preference(Context context){
        String value=context.getSharedPreferences("settings",Context.MODE_PRIVATE).getString("language","auto");
        return supported(value)?value:"auto";
    }
    @Override protected void attachBaseContext(Context base){
        String code=preference(base);
        if("auto".equals(code)){
            code="en";
            LocaleList locales=base.getResources().getConfiguration().getLocales();
            for(int i=0;i<locales.size();i++){
                String candidate=locales.get(i).getLanguage();
                if(supported(candidate)){code=candidate;break;}
            }
        }
        effectiveLanguage=code;
        Locale locale=Locale.forLanguageTag("zh".equals(code)?"zh-Hans":code);
        Configuration configuration=new Configuration(base.getResources().getConfiguration());
        configuration.setLocales(new LocaleList(locale));
        configuration.setLayoutDirection(locale);
        super.attachBaseContext(base.createConfigurationContext(configuration));
    }
    @Override public Object onRetainNonConfigurationInstance(){
        if(company==null||statuses==null)return null;
        Worksheet w=new Worksheet();
        w.company=company.getText().toString();w.domain=domain.getText().toString();
        w.language=effectiveLanguage;w.observation=observation;w.authorized=permission.isChecked();
        w.checking=!check.isEnabled();w.needsRecheck=result.getText().toString().equals(t(R.string.language_recheck));
        w.scope=scope.getText().toString();w.scopeAuthorized=scopeAuthorized.isChecked();
        w.imported=imported;w.importedCompany=importedCompany;w.importedScope=importedScope;w.records=records;
        w.assetNotes=new String[assetNotes.length];w.assetStates=new int[assetStates.length];
        for(int i=0;i<assetStates.length;i++){w.assetNotes[i]=assetNotes[i].getText().toString();w.assetStates[i]=assetStates[i].getSelectedItemPosition();}
        w.notes=new String[evidence.length];w.states=new int[statuses.length];
        for(int i=0;i<statuses.length;i++){w.notes[i]=evidence[i].getText().toString();w.states[i]=statuses[i].getSelectedItemPosition();}
        return w;
    }
    private void restoreWorksheet(){
        Object old=getLastNonConfigurationInstance();
        if(!(old instanceof Worksheet))return;
        Worksheet w=(Worksheet)old;
        company.setText(w.company);domain.setText(w.domain);permission.setChecked(w.authorized);
        scope.setText(w.scope);scopeAuthorized.setChecked(w.scopeAuthorized);
        imported=w.imported;importedCompany=w.importedCompany;importedScope=w.importedScope;if(w.records!=null)records=w.records;refreshEvidence();updateRecords();
        if(w.assetStates!=null)for(int i=0;i<Math.min(assetStates.length,w.assetStates.length);i++){assetStates[i].setSelection(Math.max(0,w.assetStates[i]));assetNotes[i].setText(w.assetNotes[i]);}
        for(int i=0;i<Math.min(statuses.length,w.states.length);i++){statuses[i].setSelection(Math.max(0,w.states[i]));evidence[i].setText(w.notes[i]);}
        if(effectiveLanguage.equals(w.language)&&!w.checking&&!w.needsRecheck&&!w.observation.isEmpty()){
            observation=w.observation;result.setText(observation);
        }else if(w.checking||w.needsRecheck||!w.observation.isEmpty()){
            observation="";result.setText(R.string.language_recheck);
        }
    }
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private String t(int id){return getString(id);}
    private void label(String text,int size){TextView v=new TextView(this);v.setText(text);v.setTextSize(size);v.setPadding(0,dp(9),0,dp(4));content.addView(v);}
    private Button button(int text,View.OnClickListener action){Button b=new Button(this);b.setText(text);b.setAllCaps(false);b.setOnClickListener(action);content.addView(b);return b;}
    private EditText edit(int hint){EditText e=new EditText(this);e.setHint(hint);e.setSingleLine(true);e.setSaveEnabled(false);content.addView(e);return e;}

    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        ai=new ChatGptClient(this);
        // Reduce accidental capture of sensitive audit notes. Sharing remains explicit.
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);
        content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(18),dp(14),dp(18),dp(18));scroll.addView(content);setContentView(scroll);
        if(Build.VERSION.SDK_INT>=30){
            getWindow().setDecorFitsSystemWindows(false);
            scroll.setOnApplyWindowInsetsListener((v,insets)->{
                android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
                v.setPadding(bars.left,bars.top,bars.right,bars.bottom);return insets;
            });scroll.requestApplyInsets();
        }
        label(t(R.string.app_name),28);label(t(R.string.intro),16);
        button(R.string.settings,v->settings());
        button(R.string.help,v->help());
        company=edit(R.string.company);domain=edit(R.string.domain);
        domain.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);
        permission=new CheckBox(this);permission.setText(R.string.permission);content.addView(permission);
        check=button(R.string.check,v->checkDomain());
        result=new TextView(this);result.setText(R.string.not_checked);result.setTextIsSelectable(true);content.addView(result);
        domain.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){revision++;permission.setChecked(false);observation="";result.setText(R.string.not_checked);}
            public void afterTextChanged(android.text.Editable e){}
        });
        label(t(R.string.enterprise_inventory),22);label(t(R.string.enterprise_notice),14);
        scope=edit(R.string.enterprise_scope);
        scopeAuthorized=new CheckBox(this);scopeAuthorized.setText(R.string.enterprise_authorization);content.addView(scopeAuthorized);
        scope.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){scopeRevision++;scopeAuthorized.setChecked(false);}
            public void afterTextChanged(android.text.Editable e){}
        });
        company.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){scopeRevision++;scopeAuthorized.setChecked(false);}
            public void afterTextChanged(android.text.Editable e){}
        });
        scopeAuthorized.setOnCheckedChangeListener((v,checked)->{scopeRevision++;updateRecords();});
        assetCategories=getResources().getStringArray(R.array.asset_categories);
        assetStateLabels=getResources().getStringArray(R.array.asset_states);
        assetNotes=new EditText[assetCategories.length];assetStates=new Spinner[assetCategories.length];
        for(int i=0;i<assetCategories.length;i++){
            label(assetCategories[i],16);
            Spinner s=new Spinner(this);s.setContentDescription(assetCategories[i]);
            ArrayAdapter<String> a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,assetStateLabels);
            a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);s.setAdapter(a);content.addView(s);assetStates[i]=s;
            assetNotes[i]=edit(R.string.asset_note);assetNotes[i].setContentDescription(assetCategories[i]+": "+t(R.string.asset_note));
        }
        criticalities=getResources().getStringArray(R.array.record_criticalities);remediationStates=getResources().getStringArray(R.array.fix_states);
        label(t(R.string.record_title),22);label(t(R.string.record_notice),14);
        recordSummary=new TextView(this);content.addView(recordSummary);updateRecords();
        button(R.string.record_manage,v->manageRecords());
        label(t(R.string.import_title),22);label(t(R.string.import_notice),14);
        severityLabels=getResources().getStringArray(R.array.import_severities);
        reviewLabels=getResources().getStringArray(R.array.import_reviews);
        button(R.string.import_pick,v->chooseEvidence());
        importedSummary=new TextView(this);content.addView(importedSummary);refreshEvidence();
        button(R.string.import_review,v->reviewEvidence());button(R.string.import_clear,v->clearEvidence());
        label(t(R.string.checklist),22);label(t(R.string.evidence_notice),14);
        controls=getResources().getStringArray(R.array.controls);
        stateLabels=getResources().getStringArray(R.array.states);
        statuses=new Spinner[controls.length];evidence=new EditText[controls.length];
        for(int i=0;i<controls.length;i++){
            label((i+1)+". "+controls[i],16);
            Spinner s=new Spinner(this);s.setContentDescription(controls[i]);ArrayAdapter<String> a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,stateLabels);a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);s.setAdapter(a);content.addView(s);statuses[i]=s;
            evidence[i]=edit(R.string.evidence);evidence[i].setContentDescription(controls[i]+": "+t(R.string.evidence));
        }
        summary=new TextView(this);content.addView(summary);
        for(EditText e:evidence)e.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int b,int c){updateSummary();}public void afterTextChanged(android.text.Editable e){}});
        for(Spinner s:statuses)s.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onItemSelected(AdapterView<?> p,View v,int pos,long id){updateSummary();}
            public void onNothingSelected(AdapterView<?> p){}
        });
        restoreWorksheet();updateSummary();button(R.string.ai_draft,v->draftAi());button(R.string.share,v->share());label(t(R.string.disclaimer),14);
        // Retained only in memory across configuration changes; process death clears evidence.
    }
    private void updateSummary(){
        int[] counts=new int[stateLabels.length];for(Spinner s:statuses){int n=s.getSelectedItemPosition();if(n>=0&&n<counts.length)counts[n]++;}
        StringBuilder text=new StringBuilder();for(int i=0;i<counts.length;i++){if(i>0)text.append("  |  ");text.append(stateLabels[i]).append(": ").append(counts[i]);}
        int documented=0;for(int i=0;i<statuses.length;i++){int n=statuses[i].getSelectedItemPosition();if(n>=1&&n<=3&&!evidence[i].getText().toString().trim().isEmpty())documented++;}
        text.append("\n").append(getString(R.string.evidence_coverage,documented,statuses.length));summary.setText(text);
    }
    private void help(){
        int id=getResources().getIdentifier("help_"+effectiveLanguage,"raw",getPackageName());
        // Do not silently play a different language; localized text is the fallback.
        if(id==0){new AlertDialog.Builder(this).setTitle(R.string.help).setMessage(R.string.help_pending).setPositiveButton(android.R.string.ok,null).show();return;}
        VideoView video=new VideoView(this);video.setVideoURI(Uri.parse("android.resource://"+getPackageName()+"/"+id));
        MediaController media=new MediaController(this);media.setAnchorView(video);video.setMediaController(media);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(R.string.help).setView(video).setPositiveButton(android.R.string.ok,null).create();
        dialog.setOnDismissListener(d->video.stopPlayback());dialog.show();video.start();
    }
    private void checkDomain(){
        if(!permission.isChecked()){result.setText(R.string.need_permission);return;}
        final String host;
        try{
            host=IDN.toASCII(domain.getText().toString().trim(),IDN.USE_STD3_ASCII_RULES).toLowerCase(Locale.ROOT);
            if(host.length()>253||!host.matches("[a-z0-9](?:[a-z0-9-]*[a-z0-9])?(?:\\.[a-z0-9](?:[a-z0-9-]*[a-z0-9])?)+")||host.matches("[0-9.]+"))throw new IllegalArgumentException();
            for(String part:host.split("\\."))if(part.length()>63)throw new IllegalArgumentException();
        }catch(Exception e){result.setText(R.string.invalid_domain);return;}
        final int requestRevision=revision;check.setEnabled(false);observation="";result.setText(R.string.running);
        executor.execute(()->{
            HttpsURLConnection c=null;String report;
            try{
                c=(HttpsURLConnection)new URL("https://"+host+"/").openConnection();c.setInstanceFollowRedirects(false);c.setConnectTimeout(8000);c.setReadTimeout(8000);c.setRequestMethod("HEAD");c.setUseCaches(false);
                int code=c.getResponseCode();StringBuilder out=new StringBuilder(host).append("\n").append(t(R.string.https_observed)).append("\nHTTP ").append(code).append("\n");
                for(String header:new String[]{"Strict-Transport-Security","Content-Security-Policy","X-Content-Type-Options","Referrer-Policy","Permissions-Policy","X-Frame-Options"}){
                    String value=c.getHeaderField(header);out.append(header).append(": ").append(t(value==null||value.trim().isEmpty()?R.string.absent:R.string.present)).append("\n");
                }
                report=out.append(t(R.string.observation_limit)).toString();
            }catch(Exception e){report=host+"\n"+t(R.string.failed);}finally{if(c!=null)c.disconnect();}
            final String output=report;runOnUiThread(()->{if(!isFinishing()&&!isDestroyed()){if(requestRevision==revision){observation=output;result.setText(output);}check.setEnabled(true);}});
        });
    }
    private void share(){
        updateSummary();StringBuilder r=new StringBuilder(t(R.string.app_name)).append("\n").append(t(R.string.company)).append(": ").append(company.getText()).append("\n").append(t(R.string.domain)).append(": ").append(domain.getText()).append("\n").append(summary.getText()).append("\n\n");
        r.append(t(R.string.enterprise_inventory)).append("\n").append(t(R.string.enterprise_scope)).append(": ").append(scope.getText()).append("\n").append(t(R.string.enterprise_authorization)).append(": ").append(scopeAuthorized.isChecked()?t(R.string.authorization_yes):t(R.string.authorization_no)).append("\n");
        for(int i=0;i<assetCategories.length;i++)r.append(assetCategories[i]).append(": ").append(assetStates[i].getSelectedItem()).append("\n").append(assetNotes[i].getText()).append("\n");
        r.append("\n").append(t(R.string.evidence_notice)).append("\n");
        for(int i=0;i<controls.length;i++)r.append(i+1).append(". ").append(controls[i]).append(": ").append(statuses[i].getSelectedItem()).append("\n").append(evidence[i].getText()).append("\n\n");
        appendRecords(r);appendEvidence(r);
        r.append(observation.isEmpty()?t(R.string.not_checked):observation).append("\n\n").append(t(R.string.disclaimer));
        new AlertDialog.Builder(this).setMessage(R.string.share_warning).setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.share,(d,w)->{
            Intent i=new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,r.toString());startActivity(Intent.createChooser(i,t(R.string.share)));
        }).show();
    }
    @Override protected void onDestroy(){if(ai!=null)ai.cancelSignIn();executor.shutdownNow();aiExecutor.shutdownNow();evidenceExecutor.shutdownNow();super.onDestroy();}
}
