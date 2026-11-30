// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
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
    private String[] controls, stateLabels;
    private String observation = "";
    private int revision = 0;
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private String t(int id){return getString(id);}
    private void label(String text,int size){TextView v=new TextView(this);v.setText(text);v.setTextSize(size);v.setPadding(0,dp(9),0,dp(4));content.addView(v);}
    private Button button(int text,View.OnClickListener action){Button b=new Button(this);b.setText(text);b.setAllCaps(false);b.setOnClickListener(action);content.addView(b);return b;}
    private EditText edit(int hint){EditText e=new EditText(this);e.setHint(hint);e.setSingleLine(true);e.setSaveEnabled(false);content.addView(e);return e;}

    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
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
        label(t(R.string.checklist),22);
        controls=getResources().getStringArray(R.array.controls);
        stateLabels=getResources().getStringArray(R.array.states);
        statuses=new Spinner[controls.length];evidence=new EditText[controls.length];
        for(int i=0;i<controls.length;i++){
            label((i+1)+". "+controls[i],16);
            Spinner s=new Spinner(this);s.setContentDescription(controls[i]);ArrayAdapter<String> a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,stateLabels);a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);s.setAdapter(a);content.addView(s);statuses[i]=s;
            evidence[i]=edit(R.string.evidence);evidence[i].setContentDescription(controls[i]+": "+t(R.string.evidence));
        }
        summary=new TextView(this);content.addView(summary);
        for(Spinner s:statuses)s.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onItemSelected(AdapterView<?> p,View v,int pos,long id){updateSummary();}
            public void onNothingSelected(AdapterView<?> p){}
        });
        updateSummary();button(R.string.share,v->share());label(t(R.string.disclaimer),14);
        // No persistence of audit evidence in this alpha. Rotation may clear the worksheet.
    }
    private void updateSummary(){
        int[] counts=new int[stateLabels.length];for(Spinner s:statuses){int n=s.getSelectedItemPosition();if(n>=0&&n<counts.length)counts[n]++;}
        StringBuilder text=new StringBuilder();for(int i=0;i<counts.length;i++){if(i>0)text.append("  |  ");text.append(stateLabels[i]).append(": ").append(counts[i]);}summary.setText(text);
    }
    private void help(){
        String lang=getResources().getConfiguration().getLocales().get(0).getLanguage();
        int id=getResources().getIdentifier("help_"+lang,"raw",getPackageName());
        if(id==0)id=getResources().getIdentifier("help_en","raw",getPackageName());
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
        for(int i=0;i<controls.length;i++)r.append(i+1).append(". ").append(controls[i]).append(": ").append(statuses[i].getSelectedItem()).append("\n").append(evidence[i].getText()).append("\n\n");
        r.append(observation.isEmpty()?t(R.string.not_checked):observation).append("\n\n").append(t(R.string.disclaimer));
        new AlertDialog.Builder(this).setMessage(R.string.share_warning).setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.share,(d,w)->{
            Intent i=new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,r.toString());startActivity(Intent.createChooser(i,t(R.string.share)));
        }).show();
    }
    @Override protected void onDestroy(){executor.shutdownNow();super.onDestroy();}
}
