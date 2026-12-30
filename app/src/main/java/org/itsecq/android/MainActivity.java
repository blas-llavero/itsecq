// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

import java.util.EnumSet;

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
public class MainActivity extends Activity {
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private LinearLayout content,pageRoot;
    private int sectionNumber=0;
    private static final int NAVY=0xff083b5c,TEAL=0xff006891,INK=0xff182635,MUTED=0xff43586b,PAPER=0xfff0f5f8,LINE=0xffc7d7e2,WHITE=0xffffffff;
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
    private HttpsCriteria httpsCriteria;
    private String httpsCompany="",httpsScope="";
    private int revision = 0;
    private static final class Asset {
        final String id;
        final String company,scope;
        String name="",product="",version="",owner="",osvPackage="",nvdCpe="";
        String networkRole="",networkAddresses="",networkInterface="",networkTransport="",networkObserved="";
        String serviceType="",serviceName="";
        String identityEvidence="",identityDate="",linkedAsset="",linkEvidence="";
        String sbomHash="",sbomImported="";int sbomIndex=-1;
        int osvEcosystem=0;
        int category,criticality;
        Asset(String c,String s){this(c,s,java.util.UUID.randomUUID().toString());}
        Asset(String c,String s,String i){company=c;scope=s;id=i;}
    }
    private ServiceDiscovery serviceDiscovery;
    private void browseServices(){
        if(Build.VERSION.SDK_INT<33){info(R.string.svc_title,t(R.string.svc_version));return;}
        if(serviceDiscovery!=null)return;
        if(!validScope()){info(R.string.svc_title,t(R.string.import_auth));return;}
        new AlertDialog.Builder(this).setTitle(R.string.svc_title).setItems(ServiceDiscovery.TYPES,(d,i)->{
            String type=ServiceDiscovery.TYPES[i];
            new AlertDialog.Builder(this).setTitle(R.string.svc_title).setMessage(t(R.string.svc_consent)+"\n\n"+type)
                .setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.language_apply,(x,y)->startBrowse(type)).show();
        }).setNegativeButton(android.R.string.cancel,null).show();
    }
    @android.annotation.TargetApi(33)
    private void startBrowse(String type){
        if(!validScope()||serviceDiscovery!=null)return;
        try{
            final NetworkInventory.Snapshot network=NetworkInventory.read(this);
            final String c=company.getText().toString(),s=scope.getText().toString();
            final int expected=scopeRevision;final boolean[] cancelled={false};
            AlertDialog progress=new AlertDialog.Builder(this).setTitle(R.string.svc_title).setMessage(R.string.svc_running)
                .setNegativeButton(android.R.string.cancel,(d,w)->{cancelled[0]=true;if(serviceDiscovery!=null)serviceDiscovery.stop(true);}).create();
            progress.setOnCancelListener(d->{cancelled[0]=true;if(serviceDiscovery!=null)serviceDiscovery.stop(true);});
            serviceDiscovery=new ServiceDiscovery(this,network,type,(names,partial,error)->{
                serviceDiscovery=null;
                if(!alive())return;
                boolean visible=progress.isShowing();progress.dismiss();
                if(cancelled[0]||!visible||expected!=scopeRevision||!sameScope(c,s))return;
                if(error){info(R.string.svc_title,t(R.string.net_error));return;}
                try{if(!network.sameConfiguration(NetworkInventory.read(this))){info(R.string.svc_title,t(R.string.net_changed));return;}}
                catch(Exception e){info(R.string.svc_title,t(R.string.net_error));return;}
                if(names.isEmpty()){info(R.string.svc_title,t(R.string.svc_empty));return;}
                selectServices(network,type,names,partial,c,s,expected);
            });
            progress.show();serviceDiscovery.start();
        }catch(Exception e){info(R.string.svc_title,t(R.string.net_error));}
    }
    private void selectServices(NetworkInventory.Snapshot network,String type,java.util.List<String> names,boolean partial,String c,String s,int expected){
        boolean[] selected=new boolean[names.size()];
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(18),dp(10),dp(18),dp(10));
        TextView notice=new TextView(this);notice.setText(type+"\n"+t(R.string.svc_notice)+(partial?"\n"+t(R.string.osv_partial):""));panel.addView(notice);
        for(int i=0;i<names.size();i++){final int index=i;CheckBox cb=new CheckBox(this);cb.setText(names.get(i));cb.setOnCheckedChangeListener((v,on)->selected[index]=on);addFieldHelp(panel,cb,names.get(i),34,null);}
        ScrollView scroll=new ScrollView(this);scroll.addView(panel);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(R.string.svc_title).setView(scroll).setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.net_import,null).create();dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            if(expected!=scopeRevision||!sameScope(c,s)){dialog.dismiss();return;}
            int count=0;for(boolean b:selected)if(b)count++;
            if(count==0){info(R.string.svc_title,t(R.string.net_select));return;}
            if(records.size()+count>100){info(R.string.svc_title,t(R.string.record_limit));return;}
            try{
                if(!network.sameConfiguration(NetworkInventory.read(this))){dialog.dismiss();info(R.string.svc_title,t(R.string.net_changed));return;}
                int added=0,skipped=0;
                for(int i=0;i<names.size();i++)if(selected[i]){
                    String name=names.get(i);boolean duplicate=false;
                    for(Asset a:scopedRecords())if("service".equals(a.networkRole)&&type.equals(a.serviceType)&&name.equals(a.serviceName)
                        &&network.iface.equals(a.networkInterface)&&network.transport.equals(a.networkTransport)){duplicate=true;break;}
                    if(duplicate){skipped++;continue;}
                    Asset a=new Asset(c,s);a.name="SVC-"+java.util.UUID.randomUUID();a.category=0;
                    a.networkRole="service";a.serviceType=type;a.serviceName=name;a.networkInterface=network.iface;
                    a.networkTransport=network.transport;a.networkObserved=java.time.Instant.now().toString();
                    records.add(a);added++;
                }
                updateRecords();dialog.dismiss();info(R.string.svc_title,getString(R.string.net_added,added,skipped));
            }catch(Exception e){dialog.dismiss();info(R.string.svc_title,t(R.string.net_error));}
        });
    }
    private void networkInventory(){
        if(!validScope()){info(R.string.net_title,t(R.string.import_auth));return;}
        new AlertDialog.Builder(this).setTitle(R.string.net_title).setMessage(R.string.net_consent)
            .setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.language_apply,(d,w)->{
                if(!validScope())return;
                try{selectNetworkInventory(NetworkInventory.read(this));}
                catch(Exception e){info(R.string.net_title,t(R.string.net_error));}
            }).show();
    }
    private String networkRole(String role){return t("local".equals(role)?R.string.net_local:"service".equals(role)?R.string.svc_record:R.string.net_gateway);}
    private String networkDetails(Asset a){
        if("service".equals(a.networkRole))return networkRole(a.networkRole)+"\n"+a.serviceName+" / "+a.serviceType+"\n"+a.networkTransport+" / "+a.networkInterface+"\nUTC: "+a.networkObserved+"\n"+t(R.string.svc_notice);
        return networkRole(a.networkRole)+"\n"+a.networkTransport+" / "+a.networkInterface+"\n"
            +t(R.string.net_addresses)+": "+a.networkAddresses+"\nUTC: "+a.networkObserved+"\n"+t(R.string.net_notice);
    }
    private void selectNetworkInventory(NetworkInventory.Snapshot snapshot){
        final String c=company.getText().toString(),s=scope.getText().toString();
        final int expected=scopeRevision;
        String[] items=new String[snapshot.candidates.size()];boolean[] selected=new boolean[items.length];
        int newCount=0;
        for(int i=0;i<items.length;i++){
            NetworkInventory.Candidate a=snapshot.candidates.get(i);
            items[i]=networkRole(a.role)+"\n"+a.addresses;
            boolean duplicate=false;
            for(Asset old:scopedRecords())if(old.networkRole.equals(a.role)&&old.networkAddresses.equals(a.addresses)
                &&old.networkInterface.equals(snapshot.iface)&&old.networkTransport.equals(snapshot.transport)){duplicate=true;break;}
            selected[i]=!duplicate;if(!duplicate)newCount++;
        }
        if(records.size()+newCount>100)java.util.Arrays.fill(selected,false);
        String header=snapshot.transport+" / "+snapshot.iface+"\nUTC: "+snapshot.checked+"\nDNS: "+(snapshot.dns.isEmpty()?"—":snapshot.dns)+"\n\n"+t(R.string.net_notice);
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(18),dp(10),dp(18),dp(10));
        TextView details=new TextView(this);details.setText(header);details.setTextIsSelectable(true);panel.addView(details);
        for(int i=0;i<items.length;i++){
            final int idx=i;CheckBox choice=new CheckBox(this);choice.setText(items[i]);choice.setChecked(selected[i]);choice.setOnCheckedChangeListener((v,on)->selected[idx]=on);addFieldHelp(panel,choice,items[i],35,null);
        }
        ScrollView scroll=new ScrollView(this);scroll.addView(panel);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(R.string.net_title).setView(scroll).setNegativeButton(android.R.string.cancel,null)
            .setPositiveButton(R.string.net_import,null).create();dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            if(expected!=scopeRevision||!sameScope(c,s)){dialog.dismiss();info(R.string.net_title,t(R.string.import_auth));return;}
            int count=0;for(boolean value:selected)if(value)count++;
            if(count==0){info(R.string.net_title,t(R.string.net_select));return;}
            if(records.size()+count>100){info(R.string.net_title,t(R.string.record_limit));return;}
            try{
                NetworkInventory.Snapshot current=NetworkInventory.read(this);
                if(!snapshot.sameConfiguration(current)){dialog.dismiss();info(R.string.net_title,t(R.string.net_changed));return;}
                int added=0,skipped=0;
                for(int i=0;i<selected.length;i++)if(selected[i]){
                    NetworkInventory.Candidate item=snapshot.candidates.get(i);
                    boolean duplicate=false;
                    for(Asset a:scopedRecords())if(a.networkRole.equals(item.role)&&a.networkAddresses.equals(item.addresses)
                        &&a.networkInterface.equals(snapshot.iface)&&a.networkTransport.equals(snapshot.transport)){duplicate=true;break;}
                    if(duplicate){skipped++;continue;}
                    // New record only; never overwrite existing assets or assert a physical identity.
                    String base="NET-"+java.util.UUID.randomUUID().toString();
                    Asset a=new Asset(c,s);a.name=base;a.category="local".equals(item.role)?2:0;
                    a.networkRole=item.role;a.networkAddresses=item.addresses;a.networkInterface=snapshot.iface;
                    a.networkTransport=snapshot.transport;a.networkObserved=snapshot.checked;
                    records.add(a);added++;
                }
                updateRecords();dialog.dismiss();info(R.string.net_title,getString(R.string.net_added,added,skipped));
            }catch(Exception e){dialog.dismiss();info(R.string.net_title,t(R.string.net_error));}
        });
    }
    private final ExecutorService nvdExecutor=Executors.newSingleThreadExecutor();
    private final java.util.Map<String,NvdClient.Result> nvdResults=new java.util.HashMap<>();
    private boolean nvdBusy=false;
    private final ExecutorService feedExecutor=Executors.newSingleThreadExecutor();
    private final FeedRefreshPolicy publicRefresh=new FeedRefreshPolicy();
    private long feedSuccessElapsed=-1;
    private String feedAttemptUtc="";
    private KevClient.Catalog startupKev;
    private EpssFeed.Feed startupEpss;
    private int startupKevState=0,startupEpssState=0;
    private TextView feedStatus;
    private final VendorFeed.Feed[] vendorFeeds=new VendorFeed.Feed[3];
    private final int[] vendorStates=new int[3];
    private String vendorSummary(int source){
        VendorFeed.Feed f=vendorFeeds[source];
        return VendorFeed.NAMES[source]+": "+autoState(vendorStates[source])+(f==null?"":" | "+getString(R.string.vendor_count,f.notices.size())+" | UTC: "+f.checked+(f.partial?" | "+t(R.string.vendor_partial):""));
    }
    private void showVendorFeeds(){
        new AlertDialog.Builder(this).setTitle(R.string.vendor_title).setItems(VendorFeed.NAMES,(d,i)->{
            VendorFeed.Feed f=vendorFeeds[i];
            StringBuilder s=new StringBuilder(t(R.string.vendor_notice)).append("\n\n").append(vendorSummary(i)).append("\n").append(VendorFeed.PAGES[i]).append("\n");
            if(f!=null)for(VendorFeed.Notice n:f.notices)s.append("\n").append(n.title).append("\n").append(n.id.isEmpty()?"":n.id+" | ").append(n.date.isEmpty()?t(R.string.vendor_date_unknown):n.date).append("\n");
            LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(18),dp(10),dp(18),dp(10));
            TextView detail=new TextView(this);detail.setText(s.toString());detail.setTextIsSelectable(true);panel.addView(detail);
            ScrollView scroll=new ScrollView(this);scroll.addView(panel);
            new AlertDialog.Builder(this).setTitle(VendorFeed.NAMES[i]).setView(scroll).setPositiveButton(android.R.string.ok,null).show();
        }).setNegativeButton(android.R.string.cancel,null).show();
    }
    private android.net.ConnectivityManager.NetworkCallback feedCallback;

    private boolean feedNetworkAvailable(){
        try{
            android.net.ConnectivityManager manager=getSystemService(android.net.ConnectivityManager.class);
            if(manager==null)return false;
            android.net.Network network=manager.getActiveNetwork();
            if(network==null)return false;
            android.net.NetworkCapabilities caps=manager.getNetworkCapabilities(network);
            return caps!=null&&caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    &&caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        }catch(SecurityException unavailable){return false;}
    }
    private void updateGuidanceConnectivity(){
        GuidanceRun run=guidance;
        if(run==null||run.restored||!run.chat)return;
        run.paused=GuidanceConnectivity.pauseAfterChange(run.paused,run.chat,run.restored,run.stopped,run.next<run.titles.length,feedNetworkAvailable());
        // Reconnection updates the indicator but never dispatches a new AI request.
        renderGuidance();
    }
    private void observeFeedNetwork(){
        android.net.ConnectivityManager manager=getSystemService(android.net.ConnectivityManager.class);
        if(manager==null||feedCallback!=null)return;
        android.net.ConnectivityManager.NetworkCallback callback=new android.net.ConnectivityManager.NetworkCallback(){
            @Override public void onCapabilitiesChanged(android.net.Network network,android.net.NetworkCapabilities caps){
                if(feedCallback!=this)return;
                updateGuidanceConnectivity();
                if(!feedNetworkAvailable()){
                    publicRefresh.disconnected();
                    updateFeedStatus();
                    if(autoAuditActive!=null){autoAuditActive.networkGate.changed();renderAutoProgress(autoAuditActive);}
                }else{
                    if(autoAuditActive!=null){autoAuditActive.networkGate.changed();renderAutoProgress(autoAuditActive);}
                    if(publicRefresh.offline())refreshFeeds(false);
                }
            }
            @Override public void onLost(android.net.Network network){
                if(feedCallback!=this)return;
                updateGuidanceConnectivity();
                if(!feedNetworkAvailable()){
                    publicRefresh.disconnected();
                    updateFeedStatus();
                    if(autoAuditActive!=null){autoAuditActive.networkGate.changed();renderAutoProgress(autoAuditActive);}
                }
            }
        };
        try{
            manager.registerDefaultNetworkCallback(callback,new android.os.Handler(getMainLooper()));
            feedCallback=callback;
        }catch(RuntimeException unavailable){
            // Manual refresh and the next foreground start still check connectivity.
        }
    }
    private void stopObservingFeedNetwork(){
        android.net.ConnectivityManager.NetworkCallback callback=feedCallback;
        feedCallback=null;
        if(callback!=null)try{
            getSystemService(android.net.ConnectivityManager.class).unregisterNetworkCallback(callback);
        }catch(RuntimeException ignored){}
    }
    private String feedText(){
        StringBuilder s=new StringBuilder(t(R.string.feed_notice)).append("\n\n");
        if(publicRefresh.offline())s.append(t(R.string.feed_offline)).append("\n");
        else if(publicRefresh.busy())s.append(t(R.string.feed_running)).append("\n");
        if(!feedAttemptUtc.isEmpty())s.append(t(R.string.feed_attempt)).append(": ").append(feedAttemptUtc).append("\n");
        s.append("CISA KEV: ").append(autoState(startupKevState)).append("\n");
        if(startupKev!=null)s.append(startupKev.version).append(" | ").append(startupKev.released).append(" | UTC: ").append(startupKev.checked).append("\n");
        s.append("FIRST EPSS: ").append(autoState(startupEpssState)).append("\n");
        if(startupEpss!=null)s.append(startupEpss.model).append(" | ").append(startupEpss.date).append(" | UTC: ").append(startupEpss.checked).append("\n");
        for(int i=0;i<vendorStates.length;i++)s.append(vendorSummary(i)).append("\n");
        if(!publicRefresh.busy()&&publicRefresh.attempted()&&(startupKevState!=1||startupEpssState!=1||vendorStates[0]!=1||vendorStates[1]!=1||vendorStates[2]!=1))s.append(t(R.string.feed_error)).append("\n");
        s.append(t(R.string.feed_private));
        return s.toString();
    }
    private void updateFeedStatus(){if(feedStatus!=null)feedStatus.setText(feedText());}
    private void refreshFeeds(boolean manual){
        if(!publicRefresh.begin(android.os.SystemClock.elapsedRealtime(),manual,feedNetworkAvailable(),autoAuditActive!=null)){
            updateFeedStatus();return;
        }
        feedAttemptUtc=java.time.Instant.now().toString();
        startupKev=null;startupEpss=null;startupKevState=0;startupEpssState=0;feedSuccessElapsed=-1;java.util.Arrays.fill(vendorFeeds,null);java.util.Arrays.fill(vendorStates,0);updateFeedStatus();
        feedExecutor.execute(()->{
            KevClient.Catalog k=null;EpssFeed.Feed e=null;
            try{k=KevClient.query();}catch(Exception ignored){}
            if(!Thread.currentThread().isInterrupted())try{e=EpssFeed.query();}catch(Exception ignored){}
            final KevClient.Catalog kk=k;final EpssFeed.Feed ee=e;
            runOnUiThread(()->{
                if(!alive())return;
                startupKev=kk;startupEpss=ee;startupKevState=kk==null?2:1;startupEpssState=ee==null?2:1;
                feedSuccessElapsed=android.os.SystemClock.elapsedRealtime();updateFeedStatus();
            });
            for(int i=0;i<VendorFeed.SOURCES.length&&!Thread.currentThread().isInterrupted();i++){
                VendorFeed.Feed f=null;try{f=VendorFeed.query(i);}catch(Exception ignored){}
                final int source=i;final VendorFeed.Feed snapshot=f;
                runOnUiThread(()->{if(!alive())return;vendorFeeds[source]=snapshot;vendorStates[source]=snapshot==null?2:1;updateFeedStatus();});
            }
            runOnUiThread(()->{
                if(!alive())return;
                boolean retry=publicRefresh.finish(feedNetworkAvailable());
                updateFeedStatus();
                if(retry)refreshFeeds(false);
            });
        });
    }
    private final ExecutorService autoAuditExecutor=Executors.newSingleThreadExecutor();
    private AutoAuditRun autoAuditActive,autoAuditLast;
    private org.json.JSONObject historicalRun;
    private static final class AutoAsset {
        final String id,name,product,version,eco,pkg,cpe;
        final boolean osv,nvd;
        final String registry;
        OsvClient.Result osvResult;NvdClient.Result nvdResult;
        String publishedVersion="",publishedChecked="";
        // 0 pending/not run, 1 success, 2 failed, 3 partial.
        int osvState,nvdState,registryState;
        AutoAsset(Asset a){
            id=a.id;name=a.name;product=a.product;version=a.version;pkg=a.osvPackage;cpe=a.nvdCpe;
            eco=a.osvEcosystem>=0&&a.osvEcosystem<OsvClient.ECOSYSTEMS.length?OsvClient.ECOSYSTEMS[a.osvEcosystem]:"";
            osv=OsvClient.valid(eco,pkg,version);nvd=NvdClient.valid(cpe,version);
            registry=osv?RegistryClient.source(eco,pkg):"";
        }
        int queries(){return (osv?1:0)+(nvd?1:0)+(registry.isEmpty()?0:1);}
        boolean matches(Asset a){
            AutoAsset now=new AutoAsset(a);return id.equals(now.id)&&name.equals(now.name)&&product.equals(now.product)&&version.equals(now.version)
                &&eco.equals(now.eco)&&pkg.equals(now.pkg)&&cpe.equals(now.cpe);
        }
    }
    private static final class AutoAuditRun {
        final int revision,total,eligible,queries;
        final java.util.List<AutoAsset> rows;
        final String started=java.time.Instant.now().toString();
        String finished="";
        volatile boolean stop=false,paused=false;
        final AuditNetworkGate networkGate=new AuditNetworkGate();
        void setPaused(boolean value){paused=value;networkGate.setPaused(value);}
        void requestStop(){stop=true;networkGate.stop();}
        boolean awaitNext(java.util.function.BooleanSupplier online){
            boolean ready=networkGate.await(online);
            if(!ready)requestStop();
            return ready;
        }
        volatile int done=0;
        int kevState=0,epssState=0;
        KevClient.Catalog kev;
        String vendorSnapshot="";
        String epssModel="",epssDate="",epssChecked="";
        java.util.Map<String,EpssFeed.Score> epssScores=java.util.Collections.emptyMap();
        AutoAuditRun(int rev,int total,int eligible,java.util.List<AutoAsset> rows){
            revision=rev;this.total=total;this.eligible=eligible;this.rows=rows;
            int n=0;for(AutoAsset a:rows)n+=a.queries();queries=n+2;
        }
    }
    private boolean autoAuditCurrent(AutoAuditRun r){
        if(r==null||r.revision!=scopeRevision||!validScope()||!cleanScope())return false;
        java.util.List<Asset> current=scopedRecords();if(current.size()!=r.total)return false;
        int eligible=0;for(Asset a:current)if(new AutoAsset(a).queries()>0)eligible++;
        if(eligible!=r.eligible)return false;
        for(AutoAsset row:r.rows){boolean found=false;for(Asset a:current)if(row.matches(a)){found=true;break;}if(!found)return false;}
        return true;
    }
    private void automaticAudit(){
        if(publicRefresh.busy()){info(R.string.feed_title,t(R.string.feed_running));return;}
        if(worksheetBusy()){info(R.string.auto_title,t(R.string.vault_busy));return;}
        if(!validScope()||!cleanScope()){info(R.string.auto_title,t(R.string.corr_scope));return;}
        if(autoAuditCurrent(autoAuditLast)){
            new AlertDialog.Builder(this).setTitle(R.string.auto_title)
                .setItems(new String[]{t(R.string.auto_start),t(R.string.auto_results)},(d,i)->{if(i==0)selectAutoAudit();else showAutoResults(autoAuditLast);})
                .setNegativeButton(android.R.string.cancel,null).show();
        }else selectAutoAudit();
    }
    private void selectAutoAudit(){
        if(worksheetBusy()||!validScope()||!cleanScope())return;
        if(!feedNetworkAvailable()){info(R.string.auto_title,t(R.string.feed_offline));return;}
        java.util.List<Asset> all=scopedRecords();java.util.List<AutoAsset> choices=new java.util.ArrayList<>();
        for(Asset a:all){AutoAsset row=new AutoAsset(a);if(row.queries()>0)choices.add(row);}
        if(choices.isEmpty()){info(R.string.auto_title,t(R.string.auto_no_mapping));return;}
        String[] labels=new String[choices.size()];boolean[] selected=new boolean[choices.size()];
        // Preselect mapped candidates for review, never for silent disclosure.
        java.util.Arrays.fill(selected,true);
        for(int i=0;i<labels.length;i++){
            AutoAsset a=choices.get(i);labels[i]=a.name+" | "+a.version+
                (a.osv?"\nOSV: "+a.eco+" / "+a.pkg+" / "+a.version:"")+(a.nvd?"\nNVD: "+a.cpe:"")+(!a.registry.isEmpty()?"\n"+a.registry+": "+a.pkg:"");
        }
        final int rev=scopeRevision;
        AlertDialog picker=new AlertDialog.Builder(this).setTitle(getString(R.string.auto_select,all.size(),choices.size()))
            .setMultiChoiceItems(labels,selected,(d,i,on)->selected[i]=on)
            .setNeutralButton(R.string.auto_all,null)
            .setNegativeButton(android.R.string.cancel,null)
            .setPositiveButton(R.string.auto_start,(d,w)->{
                java.util.List<AutoAsset> rows=new java.util.ArrayList<>();
                for(int i=0;i<selected.length;i++)if(selected[i])rows.add(choices.get(i));
                if(rows.isEmpty())return;
                AutoAuditRun run=new AutoAuditRun(rev,all.size(),choices.size(),rows);
                if(!autoAuditCurrent(run)||worksheetBusy())return;
                new AlertDialog.Builder(this).setTitle(R.string.auto_title).setMessage(t(R.string.auto_consent)+"\n"+t(R.string.registry_consent)+"\n\n"+t(R.string.kev_consent)+"\n"+t(R.string.feed_notice)+"\n\n"+getString(R.string.auto_progress,0,run.queries))
                    .setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.auto_start,(x,y)->{
                        if(autoAuditCurrent(run)&&!worksheetBusy()&&!publicRefresh.busy()&&guidanceForeground)startAutoAudit(run);
                    }).show();
            }).create();
        picker.show();
        picker.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->{
            for(int i=0;i<selected.length;i++){selected[i]=true;picker.getListView().setItemChecked(i,true);}
        });
    }
    private AlertDialog autoAuditDialog;
    private TextView autoAuditProgress;
    private void startAutoAudit(AutoAuditRun r){
        if(!feedNetworkAvailable()){info(R.string.auto_title,t(R.string.feed_offline));return;}
        autoAuditActive=r;autoAuditLast=null;
        StringBuilder vendor=new StringBuilder(t(R.string.vendor_notice)).append("\n");
        for(int i=0;i<vendorStates.length;i++)vendor.append(vendorSummary(i)).append("\n").append(VendorFeed.PAGES[i]).append("\n");
        r.vendorSnapshot=vendor.toString();
        boolean recent=feedSuccessElapsed>=0&&android.os.SystemClock.elapsedRealtime()-feedSuccessElapsed<=900000;
        final KevClient.Catalog currentKev=recent?startupKev:null;
        final EpssFeed.Feed currentEpss=recent?startupEpss:null;
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(18),dp(10),dp(18),dp(10));
        autoAuditProgress=new TextView(this);autoAuditProgress.setText(getString(R.string.auto_progress,0,r.queries));infoPanel(autoAuditProgress);panel.addView(autoAuditProgress);
        autoAuditDialog=new AlertDialog.Builder(this).setTitle(R.string.auto_title).setView(panel).setCancelable(false)
            .setNeutralButton(R.string.guidance_pause,null).setNegativeButton(R.string.guidance_stop,null).create();
        autoAuditDialog.show();
        autoAuditDialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->{
            if(r.stop)return;
            r.setPaused(!r.paused);
            autoAuditDialog.getButton(AlertDialog.BUTTON_NEUTRAL).setText(r.paused?R.string.guidance_resume:R.string.guidance_pause);
            renderAutoProgress(r);
        });
        autoAuditDialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener(v->{r.requestStop();autoAuditDialog.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(false);autoAuditDialog.getButton(AlertDialog.BUTTON_NEUTRAL).setEnabled(false);autoAuditProgress.setText(R.string.auto_stopping);});
        autoAuditExecutor.execute(()->{
            // Each selected asset still receives its own source observation.
            // Reuse only exact successful coordinates within this authorized run.
            BatchLookupMemo<OsvClient.Result> osvMemo=new BatchLookupMemo<>(100);
            BatchLookupMemo<NvdClient.Result> nvdMemo=new BatchLookupMemo<>(100);
            BatchLookupMemo<String[]> registryMemo=new BatchLookupMemo<>(100);
            try{
                if(r.awaitNext(this::feedNetworkAvailable)){try{r.kev=currentKev!=null?currentKev:r.networkGate.query(this::feedNetworkAvailable,KevClient::query);r.kevState=1;}catch(Exception e){r.kevState=2;}autoTick(r);}
                for(AutoAsset a:r.rows){
                    if(!r.awaitNext(this::feedNetworkAvailable))break;
                    if(a.osv){
                        try{a.osvResult=osvMemo.get(()->r.networkGate.query(this::feedNetworkAvailable,()->OsvClient.query(a.eco,a.pkg,a.version)),a.eco,a.pkg,a.version);a.osvState=a.osvResult.partial?3:1;}catch(Exception e){a.osvState=2;}
                        autoTick(r);
                    }
                    if(!r.awaitNext(this::feedNetworkAvailable))break;
                    if(a.nvd){
                        try{
                            a.nvdResult=nvdMemo.get(()->r.networkGate.query(this::feedNetworkAvailable,()->{
                                Thread.sleep(6100);
                                if(!r.awaitNext(this::feedNetworkAvailable))throw new java.io.InterruptedIOException();
                                return NvdClient.query(a.cpe,a.version);
                            }),a.cpe,a.version);
                            a.nvdState=a.nvdResult.partial?3:1;
                        }catch(InterruptedException e){Thread.currentThread().interrupt();r.requestStop();break;}
                        catch(Exception e){if(r.stop||Thread.currentThread().isInterrupted())break;a.nvdState=2;}
                        autoTick(r);
                    }
                    if(!r.awaitNext(this::feedNetworkAvailable))break;
                    if(!a.registry.isEmpty()){
                        try{
                            String[] observed=registryMemo.get(()->r.networkGate.query(this::feedNetworkAvailable,()->new String[]{RegistryClient.query(a.eco,a.pkg),java.time.Instant.now().toString()}),a.eco,a.pkg);
                            a.publishedVersion=observed[0];a.publishedChecked=observed[1];a.registryState=1;
                        }catch(Exception e){a.registryState=2;}
                        autoTick(r);
                    }
                }
                if(r.awaitNext(this::feedNetworkAvailable)){
                    try{
                        EpssFeed.Feed feed=currentEpss!=null?currentEpss:r.networkGate.query(this::feedNetworkAvailable,EpssFeed::query);
                        java.util.Set<String> ids=new java.util.HashSet<>();
                        for(AutoAsset a:r.rows)ids.addAll(candidateIds(a));
                        r.epssScores=feed.lookup(ids);r.epssModel=feed.model;r.epssDate=feed.date;r.epssChecked=feed.checked;r.epssState=1;
                    }catch(Exception e){r.epssState=2;}
                    autoTick(r);
                }
            }finally{
                r.finished=java.time.Instant.now().toString();
                runOnUiThread(()->{
                    if(!alive()||autoAuditActive!=r)return;
                    autoAuditActive=null;if(autoAuditDialog!=null){autoAuditDialog.dismiss();autoAuditDialog=null;}
                    if(publicRefresh.offline()&&feedCallback!=null)refreshFeeds(false);
                    if(!autoAuditCurrent(r))return;
                    autoAuditLast=r;
                    try{historicalRun=captureHistory(r);}catch(Exception e){historicalRun=null;if(guidanceForeground)Toast.makeText(this,R.string.history_error,Toast.LENGTH_LONG).show();}
                    if(guidanceForeground&&!r.stop)showAutoResults(r);
                });
            }
        });
    }
    private void autoTick(AutoAuditRun r){
        ++r.done;
        runOnUiThread(()->renderAutoProgress(r));
    }
    private void renderAutoProgress(AutoAuditRun r){
        if(alive()&&autoAuditActive==r&&autoAuditProgress!=null&&!r.stop)
            autoAuditProgress.setText((!feedNetworkAvailable()?t(R.string.feed_offline)+"\n":"")+(r.paused?t(R.string.guidance_paused)+"\n":"")+getString(R.string.auto_progress,r.done,r.queries));
    }
    private String autoState(int state){
        return t(state==1?R.string.auto_ok:state==2?R.string.auto_error:state==3?R.string.osv_partial:R.string.auto_pending);
    }
    private java.util.Set<String> candidateIds(AutoAsset a){
        java.util.Set<String> ids=new java.util.HashSet<>();
        if(a.osvResult!=null)for(OsvClient.Advisory x:a.osvResult.entries){
            if(KevClient.cve(x.id))ids.add(x.id);
            for(String alias:x.aliases.split(",\\s*"))if(KevClient.cve(alias))ids.add(alias);
        }
        if(a.nvdResult!=null)for(NvdClient.Advisory x:a.nvdResult.entries)ids.add(x.id);
        return ids;
    }
    private java.util.Set<String> kevMatches(AutoAuditRun r,AutoAsset a){return KevClient.matches(r.kev,candidateIds(a));}
    private String kevText(AutoAuditRun r,AutoAsset a,boolean details){
        if(r.kev==null)return "CISA KEV: "+autoState(r.kevState)+"\n";
        java.util.Set<String> hits=kevMatches(r,a);
        StringBuilder out=new StringBuilder(getString(R.string.kev_hits,hits.size())).append("\n");
        int count=0;
        for(String id:hits){
            if(!details&&count++>=10){out.append(t(R.string.auto_more)).append("\n");break;}
            KevClient.Entry e=r.kev.entries.get(id);
            out.append(id).append(" | ").append(t(e.ransomware?R.string.kev_ransom_known:R.string.kev_ransom_unknown)).append("\n")
                .append(t(R.string.kev_added)).append(": ").append(e.added).append(" | ").append(t(R.string.kev_due)).append(": ").append(e.due).append("\n");
            if(details)out.append(t(R.string.kev_action)).append(": ").append(e.action).append("\n");
        }
        return out.toString();
    }
    private String epssText(AutoAuditRun r,AutoAsset a,boolean details){
        if(r.epssState!=1)return "FIRST EPSS: "+autoState(r.epssState)+"\n";
        java.util.List<String> ids=new java.util.ArrayList<>();
        for(String id:candidateIds(a))if(r.epssScores.containsKey(id))ids.add(id);
        ids.sort((x,y)->{int cmp=Double.compare(r.epssScores.get(y).probability,r.epssScores.get(x).probability);return cmp==0?x.compareTo(y):cmp;});
        StringBuilder s=new StringBuilder(getString(R.string.feed_scores,ids.size(),candidateIds(a).size())).append("\n");
        int count=0;for(String id:ids){
            if(!details&&count++>=10){s.append(t(R.string.auto_more)).append("\n");break;}
            EpssFeed.Score score=r.epssScores.get(id);
            s.append(id).append(" | EPSS: ").append(String.format(java.util.Locale.ROOT,"%.4f%%",score.probability*100))
                .append(" | ").append(t(R.string.feed_percentile)).append(": ").append(String.format(java.util.Locale.ROOT,"%.2f%%",score.percentile*100)).append("\n");
        }
        return s.toString();
    }
    private String autoRow(AutoAuditRun r,AutoAsset a,boolean details){
        StringBuilder s=new StringBuilder(a.name).append(" | ").append(a.product).append(" | ").append(a.version).append("\n");
        s.append(kevText(r,a,details)).append(epssText(r,a,details));
        if(a.osv){
            s.append("OSV: ").append(autoState(a.osvState));
            if(a.osvResult!=null)s.append(" | ").append(getString(R.string.osv_count,a.osvResult.entries.size())).append(" | UTC: ").append(a.osvResult.checked);
            s.append("\n");
            if(details&&a.osvResult!=null)s.append(osvText(a.osvResult));
        }
        if(a.nvd){
            s.append("NVD: ").append(autoState(a.nvdState));
            if(a.nvdResult!=null)s.append(" | ").append(getString(R.string.osv_count,a.nvdResult.entries.size())).append(" | UTC: ").append(a.nvdResult.checked);
            s.append("\n");
            if(details&&a.nvdResult!=null)s.append(nvdText(a.nvdResult));
        }
        if(!a.registry.isEmpty()){
            s.append(a.registry).append(": ").append(autoState(a.registryState)).append("\n");
            if(a.registryState==1)s.append(t(R.string.registry_published)).append(": ").append(a.publishedVersion).append(" | UTC: ").append(a.publishedChecked).append("\n")
                .append(t(a.version.equals(a.publishedVersion)?R.string.auto_equal:R.string.auto_different)).append("\n");
            s.append(t(R.string.registry_notice)).append("\n");
        }else s.append(t(R.string.auto_vendor)).append("\n");
        if(a.osvResult!=null&&!details){
            int count=0;for(OsvClient.Advisory advisory:a.osvResult.entries){
                if(count++==10){s.append(t(R.string.auto_more)).append("\n");break;}
                s.append(advisory.id);if(!advisory.fixed.isEmpty())s.append(" | ").append(t(R.string.auto_fixed)).append(": ").append(advisory.fixed);s.append("\n");
            }
        }
        if(a.nvdResult!=null&&!details){
            int count=0;for(NvdClient.Advisory advisory:a.nvdResult.entries){if(count++==10){s.append(t(R.string.auto_more)).append("\n");break;}
                s.append(advisory.id).append(" | ").append(advisory.score).append("\n");
                if(!advisory.vendorReferences.isEmpty())s.append(t(R.string.kev_vendor_refs)).append(": ").append(advisory.vendorReferences.get(0)).append("\n");
            }
        }
        return s.toString();
    }
    private String sourceCoverage(AutoAuditRun r){
        int[] counts=new int[4];
        counts[r.kevState]++;counts[r.epssState]++;
        for(AutoAsset asset:r.rows){
            if(asset.osv)counts[asset.osvState]++;
            if(asset.nvd)counts[asset.nvdState]++;
            if(!asset.registry.isEmpty())counts[asset.registryState]++;
        }
        StringBuilder text=new StringBuilder();
        for(int state:new int[]{1,3,2,0})text.append(autoState(state)).append(": ").append(counts[state]).append("\n");
        return text.toString();
    }
    private String autoSummary(AutoAuditRun r){
        return t(R.string.auto_notice)+"\n"+t(R.string.feed_epss_notice)+"\nFIRST EPSS: "+autoState(r.epssState)+(r.epssState==1?" | "+r.epssModel+" | "+r.epssDate+" | UTC: "+r.epssChecked:"")+"\n"+EpssFeed.SOURCE+"\n"+t(R.string.kev_notice)+"\nCISA KEV: "+autoState(r.kevState)+(r.kev==null?"":" | "+r.kev.version+" | "+r.kev.released+" | UTC: "+r.kev.checked)+"\n"+KevClient.SOURCE+"\nUTC: "+r.started+" — "+r.finished+"\n"+
            getString(R.string.auto_coverage,r.total,r.eligible,r.rows.size())+"\n"+getString(R.string.auto_progress,r.done,r.queries)+"\n"+
            (r.stop?t(R.string.auto_stopped)+"\n":"")+sourceCoverage(r)+"\n"+r.vendorSnapshot;
    }
    private void showAutoResults(AutoAuditRun r){
        if(!autoAuditCurrent(r))return;
        java.util.List<AutoAsset> ordered=new java.util.ArrayList<>(r.rows);
        ordered.sort((a,b)->Integer.compare(kevMatches(r,b).size(),kevMatches(r,a).size()));
        String[] labels=new String[ordered.size()];
        for(int i=0;i<labels.length;i++)labels[i]=autoRow(r,ordered.get(i),false);
        new AlertDialog.Builder(this).setTitle(R.string.auto_results).setItems(labels,(d,i)->{
            if(autoAuditCurrent(r))info(R.string.auto_results,autoSummary(r)+"\n"+autoRow(r,ordered.get(i),true));
        }).setNeutralButton(R.string.auto_summary,(d,w)->info(R.string.auto_results,autoSummary(r)))
            .setPositiveButton(android.R.string.ok,null).show();
    }
    private boolean historyMatches(org.json.JSONObject h,String c,String sc,String dom){
        return h!=null&&c.equals(h.optString("company"))&&sc.equals(h.optString("scope"))&&dom.equals(h.optString("domain"));
    }
    private boolean historyMatchesCurrent(){
        return company!=null&&historyMatches(historicalRun,company.getText().toString(),scope.getText().toString(),domain.getText().toString());
    }
    private org.json.JSONObject captureHistory(AutoAuditRun r)throws Exception{
        org.json.JSONArray rows=new org.json.JSONArray();
        org.json.JSONObject h=new org.json.JSONObject().put("schema",1).put("company",company.getText().toString())
            .put("scope",scope.getText().toString()).put("domain",domain.getText().toString())
            .put("started",r.started).put("finished",r.finished).put("stopped",r.stop).put("qualityVersion",SourceQuality.VERSION)
            .put("total",r.total).put("eligible",r.eligible).put("selected",r.rows.size())
            .put("done",r.done).put("queries",r.queries).put("kevState",r.kevState).put("epssState",r.epssState)
            .put("epssModel",r.epssModel).put("epssDate",r.epssDate).put("epssChecked",r.epssChecked)
            .put("kevVersion",r.kev==null?"":r.kev.version).put("kevChecked",r.kev==null?"":r.kev.checked)
            .put("rows",rows).put("truncated",false);
        int entries=0;boolean limited=false;
        for(AutoAsset a:r.rows){
            org.json.JSONArray advisories=new org.json.JSONArray(),scores=new org.json.JSONArray();
            org.json.JSONObject row=new org.json.JSONObject().put("id",a.id).put("name",a.name).put("product",a.product).put("version",a.version)
                .put("eco",a.eco).put("package",a.pkg).put("cpe",a.cpe)
                .put("osvState",a.osvState).put("nvdState",a.nvdState).put("registryState",a.registryState)
                .put("osvChecked",a.osvResult==null?"":a.osvResult.checked).put("nvdChecked",a.nvdResult==null?"":a.nvdResult.checked)
                .put("osvCount",a.osvResult==null?0:a.osvResult.entries.size()).put("nvdCount",a.nvdResult==null?0:a.nvdResult.entries.size())
                .put("registry",a.registry).put("publishedVersion",a.publishedVersion).put("publishedChecked",a.publishedChecked)
                .put("advisories",advisories).put("scores",scores);
            if(a.osvResult!=null)for(OsvClient.Advisory x:a.osvResult.entries){
                if(entries>=HistoryPolicy.MAX_ENTRIES){limited=true;break;}
                advisories.put(new org.json.JSONObject().put("source","OSV").put("id",x.id).put("aliases",x.aliases).put("modified",x.modified).put("fixed",x.fixed).put("cvss",""));entries++;
            }
            if(a.nvdResult!=null)for(NvdClient.Advisory x:a.nvdResult.entries){
                if(entries>=HistoryPolicy.MAX_ENTRIES){limited=true;break;}
                advisories.put(new org.json.JSONObject().put("source","NVD").put("id",x.id).put("aliases","").put("modified",x.modified).put("fixed","").put("cvss",x.score));entries++;
            }
            for(String id:new java.util.TreeSet<>(candidateIds(a))){
                if(entries>=HistoryPolicy.MAX_ENTRIES){limited=true;break;}
                EpssFeed.Score score=r.epssScores.get(id);
                org.json.JSONObject value=new org.json.JSONObject().put("id",id);
                if(r.kevState==1&&r.kev!=null)value.put("kev",r.kev.entries.containsKey(id));
                if(score!=null)value.put("epss",score.probability).put("percentile",score.percentile);
                if(value.length()>1){scores.put(value);entries++;}
            }
            rows.put(row);
            if(!HistoryPolicy.fits(h.toString())){rows.remove(rows.length()-1);limited=true;break;}
        }
        h.put("truncated",limited);
        return validateHistory(h,company.getText().toString(),scope.getText().toString(),domain.getText().toString());
    }
    private String historyField(org.json.JSONObject o,String key,int max)throws Exception{
        String v=o.getString(key);if(v.length()>max)throw new java.io.IOException("History field");return v;
    }
    private org.json.JSONObject validateHistory(org.json.JSONObject h,String c,String sc,String dom)throws Exception{
        if(!HistoryPolicy.fits(h.toString())||h.getInt("schema")!=1||!historyMatches(h,c,sc,dom)
            ||!HistoryPolicy.timestamp(h.getString("started"))||!HistoryPolicy.timestamp(h.getString("finished")))throw new java.io.IOException("History scope or format");
        if(h.has("qualityVersion")&&SourceQuality.integer(h.get("qualityVersion"))!=SourceQuality.VERSION)throw new java.io.IOException("History quality");
        h.getBoolean("stopped");boolean truncated=h.getBoolean("truncated");
        int total=h.getInt("total"),eligible=h.getInt("eligible"),selected=h.getInt("selected"),done=h.getInt("done"),queries=h.getInt("queries");
        if(total<0||total>100||eligible<0||eligible>total||selected<1||selected>eligible||done<0||done>queries||queries<2||queries>302)throw new java.io.IOException("History counts");
        if(!HistoryPolicy.state(h.getInt("kevState"))||!HistoryPolicy.state(h.getInt("epssState")))throw new java.io.IOException("History state");
        for(String key:new String[]{"epssModel","epssDate","epssChecked","kevVersion","kevChecked"})historyField(h,key,120);
        for(String source:new String[]{"kev","epss"})
            if(!HistoryPolicy.observationTimestamp(h.getInt(source+"State"),h.getString(source+"Checked")))throw new java.io.IOException("History feed provenance");
        org.json.JSONArray rows=h.getJSONArray("rows");
        if(rows.length()>selected||(!truncated&&rows.length()!=selected))throw new java.io.IOException("History rows");
        java.util.Set<String> ids=new java.util.HashSet<>();int count=0;
        for(int i=0;i<rows.length();i++){
            org.json.JSONObject row=rows.getJSONObject(i);String id=row.getString("id");
            if(!java.util.UUID.fromString(id).toString().equals(id)||!ids.add(id))throw new java.io.IOException("History ID");
            for(String key:new String[]{"name","product","version","eco","package","cpe","registry","publishedVersion"})historyField(row,key,1024);
            for(String key:new String[]{"osvChecked","nvdChecked","publishedChecked"}){String time=historyField(row,key,64);if(!time.isEmpty()&&!HistoryPolicy.timestamp(time))throw new java.io.IOException("History time");}
            for(String key:new String[]{"osvState","nvdState","registryState"})if(!HistoryPolicy.state(row.getInt(key)))throw new java.io.IOException("History state");
            for(String source:new String[]{"osv","nvd"})
                if(!HistoryPolicy.observationTimestamp(row.getInt(source+"State"),row.getString(source+"Checked")))throw new java.io.IOException("History observation provenance");
            if(!HistoryPolicy.observationTimestamp(row.getInt("registryState"),row.getString("publishedChecked")))throw new java.io.IOException("History registry provenance");
            int osv=row.getInt("osvCount"),nvd=row.getInt("nvdCount");if(!HistoryPolicy.consistentCount(row.getInt("osvState"),osv)||!HistoryPolicy.consistentCount(row.getInt("nvdState"),nvd))throw new java.io.IOException("History count");
            org.json.JSONArray adv=row.getJSONArray("advisories"),scores=row.getJSONArray("scores");count+=adv.length()+scores.length();
            if(count>HistoryPolicy.MAX_ENTRIES||adv.length()>osv+nvd||(!truncated&&adv.length()!=osv+nvd))throw new java.io.IOException("History limit");
            int storedOsv=0,storedNvd=0;
            for(int j=0;j<adv.length();j++){
                org.json.JSONObject entry=adv.getJSONObject(j);String source=entry.getString("source"),aid=entry.getString("id");
                if(!("OSV".equals(source)&&HistoryPolicy.advisory(aid)||"NVD".equals(source)&&HistoryPolicy.cve(aid)))throw new java.io.IOException("Advisory");
                if("OSV".equals(source))storedOsv++;else storedNvd++;
                for(String key:new String[]{"aliases","modified","fixed","cvss"})historyField(entry,key,1024);
            }
            if(!HistoryPolicy.sourceCounts(osv,nvd,storedOsv,storedNvd,truncated))throw new java.io.IOException("History source counts");
            java.util.Set<String> scoreIds=new java.util.HashSet<>();
            for(int j=0;j<scores.length();j++){
                org.json.JSONObject entry=scores.getJSONObject(j);
                if(!HistoryPolicy.cve(entry.getString("id"))||!scoreIds.add(entry.getString("id")))throw new java.io.IOException("CVE");
                if(!HistoryPolicy.scoreSource(entry.has("kev"),entry.has("epss"),h.getInt("kevState"),h.getInt("epssState")))throw new java.io.IOException("History score source");
                if(entry.has("kev"))entry.getBoolean("kev");
                if(entry.has("epss")!=entry.has("percentile")||entry.has("epss")&&(!HistoryPolicy.unit(entry.getDouble("epss"))||!HistoryPolicy.unit(entry.getDouble("percentile"))))throw new java.io.IOException("EPSS");
            }
        }
        return h;
    }
    private boolean historyClockConsistent(org.json.JSONObject h){
        try{
            String finish=h.getString("finished");
            if(!HistoryPolicy.chronological(h.getString("started"),finish))return false;
            for(String source:new String[]{"kev","epss"})
                if(!HistoryPolicy.observationTime(h.getInt(source+"State"),h.getString(source+"Checked"),finish))return false;
            org.json.JSONArray rows=h.getJSONArray("rows");
            for(int i=0;i<rows.length();i++){
                org.json.JSONObject row=rows.getJSONObject(i);
                for(String source:new String[]{"osv","nvd"})
                    if(!HistoryPolicy.observationTime(row.getInt(source+"State"),row.getString(source+"Checked"),finish))return false;
                if(!HistoryPolicy.observationTime(row.getInt("registryState"),row.getString("publishedChecked"),finish))return false;
            }
            return true;
        }catch(Exception e){return false;}
    }
    private String historicalText()throws Exception{
        org.json.JSONObject h=historicalRun;
        StringBuilder out=new StringBuilder(t(R.string.history_notice)).append("\n\nUTC: ").append(h.getString("started")).append(" — ").append(h.getString("finished")).append("\n")
            .append(getString(R.string.auto_coverage,h.getInt("total"),h.getInt("eligible"),h.getInt("selected"))).append("\n")
            .append(getString(R.string.auto_progress,h.getInt("done"),h.getInt("queries"))).append("\n");
        if(!historyClockConsistent(h))out.append(t(R.string.history_clock_warning)).append("\n");
        if(h.getBoolean("stopped"))out.append(t(R.string.auto_stopped)).append("\n");
        if(h.getBoolean("truncated"))out.append(t(R.string.history_truncated)).append("\n");
        out.append("CISA KEV: ").append(autoState(h.getInt("kevState"))).append(" | ").append(h.getString("kevVersion")).append(" | UTC: ").append(h.getString("kevChecked")).append("\n")
            .append("FIRST EPSS: ").append(autoState(h.getInt("epssState"))).append(" | ").append(h.getString("epssModel")).append(" | ").append(h.getString("epssDate")).append(" | UTC: ").append(h.getString("epssChecked")).append("\n")
            .append(t(R.string.nvd_attribution)).append("\n");
        org.json.JSONArray rows=h.getJSONArray("rows");
        for(int i=0;i<rows.length();i++){
            org.json.JSONObject row=rows.getJSONObject(i);
            out.append("\n").append(row.getString("name")).append(" | ").append(row.getString("product")).append(" | ").append(row.getString("version")).append("\n")
                .append("OSV: ").append(autoState(row.getInt("osvState"))).append(" | ").append(HistoryPolicy.observedCount(row.getInt("osvState"),row.getInt("osvCount"))).append(" | UTC: ").append(row.getString("osvChecked")).append("\n")
                .append("NVD: ").append(autoState(row.getInt("nvdState"))).append(" | ").append(HistoryPolicy.observedCount(row.getInt("nvdState"),row.getInt("nvdCount"))).append(" | UTC: ").append(row.getString("nvdChecked")).append("\n");
            if(!row.getString("registry").isEmpty())out.append(row.getString("registry")).append(": ").append(autoState(row.getInt("registryState"))).append(" | ").append(row.getString("publishedVersion")).append(" | UTC: ").append(row.getString("publishedChecked")).append("\n");
            org.json.JSONArray adv=row.getJSONArray("advisories"),scores=row.getJSONArray("scores");
            for(int j=0;j<adv.length();j++){org.json.JSONObject entry=adv.getJSONObject(j);out.append(entry.getString("source")).append(" | ").append(entry.getString("id")).append(" | ").append(entry.getString("aliases")).append(" | ").append(entry.getString("cvss")).append(" | ").append(entry.getString("modified")).append(" | ").append(entry.getString("fixed")).append("\n");}
            for(int j=0;j<scores.length();j++){org.json.JSONObject entry=scores.getJSONObject(j);out.append(entry.getString("id"));if(entry.has("kev"))out.append(" | KEV: ").append(t(entry.getBoolean("kev")?R.string.present:R.string.absent));if(entry.has("epss"))out.append(" | EPSS: ").append(String.format(java.util.Locale.ROOT,"%.4f%%",entry.getDouble("epss")*100)).append(" | ").append(t(R.string.feed_percentile)).append(": ").append(String.format(java.util.Locale.ROOT,"%.2f%%",entry.getDouble("percentile")*100));out.append("\n");}
        }
        return out.toString();
    }
    private void showHistory(){
        if(!historyMatchesCurrent()){info(R.string.history_title,t(R.string.history_empty));return;}
        try{
            TextView detail=new TextView(this);detail.setText(historicalText());detail.setTextIsSelectable(true);infoPanel(detail);
            ScrollView scroll=new ScrollView(this);scroll.addView(detail);
            new AlertDialog.Builder(this).setTitle(R.string.history_title).setView(scroll).setPositiveButton(android.R.string.ok,null).show();
        }catch(Exception e){info(R.string.history_title,t(R.string.history_error));}
    }
    private void appendAutoAudit(StringBuilder report){
        AutoAuditRun r=autoAuditLast;if(!autoAuditCurrent(r))return;
        report.append("\n\n").append(t(R.string.auto_title)).append("\n").append(autoSummary(r)).append("\n")
            .append(t(R.string.nvd_attribution)).append("\n");
        for(AutoAsset a:r.rows)report.append("\n").append(autoRow(r,a,false));
    }
    private void chooseNvd(){
        if(nvdBusy||autoAuditActive!=null){info(R.string.nvd_title,t(R.string.running));return;}
        if(!validScope()){info(R.string.nvd_title,t(R.string.import_auth));return;}
        java.util.ArrayList<Asset> list=scopedRecords();
        if(list.isEmpty()){info(R.string.nvd_title,t(R.string.osv_no_assets));return;}
        String[] items=new String[list.size()];
        for(int i=0;i<items.length;i++){
            Asset a=list.get(i);NvdClient.Result r=nvdResults.get(a.id);
            items[i]=a.name+" · "+a.product+" "+a.version+(r==null?"":" · "+r.entries.size());
        }
        new AlertDialog.Builder(this).setTitle(R.string.nvd_title).setItems(items,(d,i)->nvdAsset(list.get(i)))
            .setNegativeButton(android.R.string.cancel,null).show();
    }
    private void nvdAsset(Asset asset){
        if(!sameScope(asset.company,asset.scope))return;
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(18),dp(10),dp(18),dp(10));
        EditText cpe=formField(panel,R.string.nvd_cpe,asset.nvdCpe,512);
        TextView versionLabel=new TextView(this);versionLabel.setText(t(R.string.record_version)+": "+asset.version);panel.addView(versionLabel);
        TextView notice=new TextView(this);notice.setText(R.string.nvd_notice);panel.addView(notice);
        Button dictionary=new Button(this);dictionary.setText(R.string.nvd_dictionary);styleButton(dictionary,R.string.nvd_dictionary);panel.addView(dictionary,verticalParams(4,4));
        dictionary.setOnClickListener(v->{try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://nvd.nist.gov/products/cpe/search")));}catch(Exception e){info(R.string.nvd_title,t(R.string.nvd_error));}});
        Button saveMapping=aiButton(panel,R.string.auto_mapping_save,v->{});
        ScrollView scroll=new ScrollView(this);scroll.addView(panel);
        AlertDialog.Builder builder=new AlertDialog.Builder(this).setTitle(R.string.nvd_title).setView(scroll).setNegativeButton(android.R.string.cancel,null)
            .setPositiveButton(R.string.nvd_query,null);
        NvdClient.Result previous=nvdResults.get(asset.id);
        if(previous!=null)builder.setNeutralButton(R.string.osv_results,(d,w)->info(R.string.nvd_title,nvdText(previous)));
        AlertDialog dialog=builder.create();dialog.show();
        saveMapping.setOnClickListener(v->{
            String value=cpe.getText().toString().trim();
            if(!NvdClient.valid(value,asset.version)){cpe.setError(t(R.string.nvd_invalid));return;}
            if(!sameScope(asset.company,asset.scope)||!records.contains(asset)||nvdBusy||autoAuditActive!=null)return;
            asset.nvdCpe=value;nvdResults.remove(asset.id);autoAuditLast=null;dialog.dismiss();
        });
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String value=cpe.getText().toString().trim(),version=asset.version,product=asset.product;
            if(!NvdClient.valid(value,version)){cpe.setError(t(R.string.nvd_invalid));return;}
            if(!sameScope(asset.company,asset.scope)||nvdBusy){dialog.dismiss();return;}
            dialog.dismiss();
            new AlertDialog.Builder(this).setTitle(R.string.nvd_title).setMessage(t(R.string.nvd_consent)+"\n\n"+value)
                .setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.nvd_query,(d,w)->{
                    if(!sameScope(asset.company,asset.scope)||!records.contains(asset)||!asset.version.equals(version)||!asset.product.equals(product)||nvdBusy)return;
                    asset.nvdCpe=value;nvdResults.remove(asset.id);
                    final int expected=scopeRevision;nvdBusy=true;
                    Toast.makeText(this,R.string.running,Toast.LENGTH_SHORT).show();
                    nvdExecutor.execute(()->{
                        try{
                            NvdClient.Result result=NvdClient.query(value,version);
                            runOnUiThread(()->{
                                if(!alive())return;nvdBusy=false;
                                if(expected!=scopeRevision||!sameScope(asset.company,asset.scope)||!records.contains(asset)
                                    ||!asset.version.equals(version)||!asset.product.equals(product)||!asset.nvdCpe.equals(value))return;
                                nvdResults.put(asset.id,result);info(R.string.nvd_title,nvdText(result));
                            });
                        }catch(Exception e){runOnUiThread(()->{if(alive()){nvdBusy=false;info(R.string.nvd_title,t(R.string.nvd_error));}});}
                    });
                }).show();
        });
    }
    private String nvdText(NvdClient.Result r){
        StringBuilder text=new StringBuilder("NVD / "+r.cpe+"\nUTC: "+r.checked+"\n");
        text.append(t(R.string.nvd_attribution)).append("\n").append(getString(R.string.osv_count,r.entries.size())).append("\n")
            .append(t(R.string.nvd_notice)).append("\n");
        if(r.partial)text.append(t(R.string.osv_partial)).append(" (").append(r.total).append(")\n");
        if(r.entries.isEmpty())text.append(t(R.string.osv_empty)).append("\n");
        for(NvdClient.Advisory a:r.entries){
            text.append("\n").append(a.id).append(" | ").append(a.status).append("\n");
            text.append(a.score.isEmpty()?t(R.string.nvd_no_score):a.score).append("\n");
            text.append(a.description).append("\n").append(a.modified).append("\nhttps://nvd.nist.gov/vuln/detail/").append(a.id).append("\n");
            if(!a.vendorReferences.isEmpty()){text.append(t(R.string.kev_vendor_refs)).append("\n");for(String ref:a.vendorReferences)text.append(ref).append("\n");}
        }
        return text.toString();
    }
    private final ExecutorService osvExecutor=Executors.newSingleThreadExecutor();
    private final java.util.Map<String,OsvClient.Result> osvResults=new java.util.HashMap<>();
    private boolean osvBusy=false;
    private void chooseOsv(){
        if(osvBusy||autoAuditActive!=null){info(R.string.osv_title,t(R.string.running));return;}
        if(!validScope()){info(R.string.osv_title,t(R.string.import_auth));return;}
        java.util.ArrayList<Asset> list=scopedRecords();
        if(list.isEmpty()){info(R.string.osv_title,t(R.string.osv_no_assets));return;}
        String[] items=new String[list.size()];
        for(int i=0;i<items.length;i++){
            Asset a=list.get(i);OsvClient.Result r=osvResults.get(a.id);
            items[i]=a.name+" · "+a.product+" "+a.version+(r==null?"":" · "+r.entries.size());
        }
        new AlertDialog.Builder(this).setTitle(R.string.osv_title).setItems(items,(d,i)->osvAsset(list.get(i)))
            .setNegativeButton(android.R.string.cancel,null).show();
    }
    private void osvAsset(Asset asset){
        if(!sameScope(asset.company,asset.scope))return;
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(18),dp(10),dp(18),dp(10));
        Spinner eco=formSpinner(panel,R.string.osv_ecosystem,OsvClient.ECOSYSTEMS,asset.osvEcosystem);
        EditText pkg=formField(panel,R.string.osv_package,asset.osvPackage,150);
        TextView versionLabel=new TextView(this);versionLabel.setText(t(R.string.record_version)+": "+asset.version);panel.addView(versionLabel);
        TextView notice=new TextView(this);notice.setText(R.string.osv_notice);panel.addView(notice);
        Button saveMapping=aiButton(panel,R.string.auto_mapping_save,v->{});
        ScrollView scroll=new ScrollView(this);scroll.addView(panel);
        AlertDialog.Builder builder=new AlertDialog.Builder(this).setTitle(R.string.osv_title).setView(scroll).setNegativeButton(android.R.string.cancel,null)
            .setPositiveButton(R.string.osv_query,null);
        OsvClient.Result previous=osvResults.get(asset.id);
        if(previous!=null)builder.setNeutralButton(R.string.osv_results,(d,w)->showOsv(previous));
        AlertDialog dialog=builder.create();dialog.show();
        saveMapping.setOnClickListener(v->{
            String name=pkg.getText().toString().trim();int index=eco.getSelectedItemPosition();
            if(!OsvClient.valid(OsvClient.ECOSYSTEMS[index],name,asset.version)){pkg.setError(t(R.string.osv_invalid));return;}
            if(!sameScope(asset.company,asset.scope)||!records.contains(asset)||osvBusy||autoAuditActive!=null)return;
            asset.osvPackage=name;asset.osvEcosystem=index;osvResults.remove(asset.id);autoAuditLast=null;dialog.dismiss();
        });
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String name=pkg.getText().toString().trim();int index=eco.getSelectedItemPosition();
            String ecosystem=OsvClient.ECOSYSTEMS[index],version=asset.version;
            if(!OsvClient.valid(ecosystem,name,version)){pkg.setError(t(R.string.osv_invalid));return;}
            if(!sameScope(asset.company,asset.scope)||osvBusy){dialog.dismiss();return;}
            dialog.dismiss();
            new AlertDialog.Builder(this).setTitle(R.string.osv_title).setMessage(t(R.string.osv_consent)+"\n\n"+ecosystem+" / "+name+" / "+version)
                .setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.osv_query,(d,w)->{
                    if(!sameScope(asset.company,asset.scope)||!records.contains(asset)||!asset.version.equals(version)||osvBusy)return;
                    asset.osvPackage=name;asset.osvEcosystem=index;osvResults.remove(asset.id);
                    final int expected=scopeRevision;osvBusy=true;
                    Toast.makeText(this,R.string.running,Toast.LENGTH_SHORT).show();
                    osvExecutor.execute(()->{
                        try{
                            OsvClient.Result result=OsvClient.query(ecosystem,name,version);
                            runOnUiThread(()->{
                                if(!alive())return;osvBusy=false;
                                if(expected!=scopeRevision||!sameScope(asset.company,asset.scope)||!records.contains(asset)
                                    ||!asset.version.equals(version)||!asset.osvPackage.equals(name)||asset.osvEcosystem!=index)return;
                                osvResults.put(asset.id,result);showOsv(result);
                            });
                        }catch(Exception e){runOnUiThread(()->{if(alive()){osvBusy=false;info(R.string.osv_title,t(R.string.osv_error));}});}
                    });
                }).show();
        });
    }
    private String osvText(OsvClient.Result r){
        StringBuilder text=new StringBuilder(r.ecosystem+" / "+r.pkg+" / "+r.version+"\nUTC: "+r.checked+"\n");
        text.append(getString(R.string.osv_count,r.entries.size())).append("\n").append(t(R.string.osv_notice)).append("\n");
        if(r.partial)text.append(t(R.string.osv_partial)).append("\n");
        if(r.entries.isEmpty())text.append(t(R.string.osv_empty)).append("\n");
        for(OsvClient.Advisory a:r.entries){
            text.append("\n").append(a.id).append("\n");
            if(!a.aliases.isEmpty())text.append(a.aliases).append("\n");
            text.append(a.summary).append("\n").append(a.modified).append("\nhttps://osv.dev/vulnerability/").append(a.id).append("\n");
            if(!a.fixed.isEmpty())text.append(t(R.string.auto_fixed)).append(": ").append(a.fixed).append("\n");
        }
        return text.toString();
    }
    private void showOsv(OsvClient.Result r){
        info(R.string.osv_results,osvText(r));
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
    private int fieldHelpIndex(int label){
        if(label==R.string.company)return 0;
        if(label==R.string.domain)return 1;
        if(label==R.string.enterprise_scope)return 2;
        if(label==R.string.asset_note)return 3;
        if(label==R.string.evidence)return 4;
        if(label==R.string.record_name)return 5;
        if(label==R.string.record_category)return 6;
        if(label==R.string.record_product)return 7;
        if(label==R.string.record_version)return 8;
        if(label==R.string.record_owner)return 9;
        if(label==R.string.record_criticality)return 10;
        if(label==R.string.record_link)return 11;
        if(label==R.string.fix_action)return 12;
        if(label==R.string.fix_due)return 13;
        if(label==R.string.fix_state)return 14;
        if(label==R.string.fix_retest)return 15;
        if(label==R.string.identity_evidence)return 16;
        if(label==R.string.identity_target)return 17;
        if(label==R.string.osv_ecosystem)return 18;
        if(label==R.string.osv_package)return 19;
        if(label==R.string.nvd_cpe)return 20;
        if(label==R.string.local_ai_endpoint)return 21;
        if(label==R.string.local_ai_attest)return 22;
        if(label==R.string.local_ai_model)return 23;
        if(label==R.string.ai_model)return 24;
        if(label==R.string.language_settings)return 25;
        if(label==R.string.guidance_mode)return 26;
        if(label==R.string.guidance_engine)return 27;
        if(label==R.string.permission)return 28;
        if(label==R.string.enterprise_authorization)return 29;
        if(label==R.string.import_severity)return 30;
        if(label==R.string.import_review_status)return 31;
        throw new IllegalArgumentException("Unmapped help field");
    }
    private Spinner formSpinner(LinearLayout panel,int label,String[] values,int selection){
        TextView heading=new TextView(this);heading.setText(label);heading.setTextColor(NAVY);bold(heading);heading.setPadding(0,dp(6),0,dp(3));panel.addView(heading);
        Spinner s=new Spinner(this);s.setAdapter(styledChoices(values));styleSpinner(s);
        s.setSelection(Math.max(0,selection));s.setContentDescription(t(label));addFieldHelp(panel,s,t(label),fieldHelpIndex(label),null);return s;
    }
    private EditText formField(LinearLayout panel,int label,String initial,int max){
        TextView heading=new TextView(this);heading.setText(label);heading.setTextColor(NAVY);bold(heading);heading.setPadding(0,dp(6),0,dp(3));panel.addView(heading);
        EditText e=new EditText(this);styleField(e);e.setSaveEnabled(false);e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);e.setSingleLine(true);e.setHint(label);e.setContentDescription(t(label));
        e.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(max)});e.setText(initial);addFieldHelp(panel,e,t(label),fieldHelpIndex(label),null);return e;
    }
    private boolean verifiedIdentity(Asset a){return a.networkRole.isEmpty()&&!a.identityEvidence.isEmpty()&&!a.identityDate.isEmpty();}
    private Asset verifiedTarget(Asset observation){
        for(Asset a:scopedRecords())if(a.id.equals(observation.linkedAsset)&&verifiedIdentity(a))return a;
        return null;
    }
    private void clearIdentityLinks(Asset target){
        for(Asset a:records)if(target.id.equals(a.linkedAsset)){a.linkedAsset="";a.linkEvidence="";}
    }
    private void reviewIdentities(){
        if(!validScope()){info(R.string.identity_title,t(R.string.import_auth));return;}
        java.util.ArrayList<Asset> list=scopedRecords();
        if(list.isEmpty()){info(R.string.identity_title,t(R.string.osv_no_assets));return;}
        String[] items=new String[list.size()];
        for(int i=0;i<items.length;i++){
            Asset a=list.get(i);
            items[i]=a.name+"\n"+(a.networkRole.isEmpty()?(verifiedIdentity(a)?t(R.string.identity_verified):t(R.string.identity_pending)):
                networkRole(a.networkRole)+" · "+(verifiedTarget(a)==null?t(R.string.record_unlinked):verifiedTarget(a).name));
        }
        new AlertDialog.Builder(this).setTitle(R.string.identity_title).setItems(items,(d,i)->{
            Asset a=list.get(i);
            if(!records.contains(a)||!sameScope(a.company,a.scope))return;
            if(a.networkRole.isEmpty())verifyIdentity(a);else linkObservation(a);
        }).setNegativeButton(android.R.string.cancel,null).show();
    }
    private void verifyIdentity(Asset a){
        final int expected=scopeRevision;
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(18),dp(10),dp(18),dp(10));
        TextView notice=new TextView(this);notice.setText(a.name+"\n"+t(R.string.identity_notice));panel.addView(notice);
        EditText evidence=formField(panel,R.string.identity_evidence,a.identityEvidence,500);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(R.string.identity_title).setView(panel).setNegativeButton(android.R.string.cancel,null)
            .setNeutralButton(R.string.identity_revoke,(d,w)->{
                if(expected!=scopeRevision||!records.contains(a)||!sameScope(a.company,a.scope))return;
                new AlertDialog.Builder(this).setMessage(R.string.identity_revoke_notice).setNegativeButton(android.R.string.cancel,null)
                    .setPositiveButton(R.string.language_apply,(x,y)->{if(expected==scopeRevision&&records.contains(a)&&sameScope(a.company,a.scope)){a.identityEvidence="";a.identityDate="";clearIdentityLinks(a);}}).show();
            }).setPositiveButton(R.string.identity_confirm,null).create();dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            if(expected!=scopeRevision||!records.contains(a)||!sameScope(a.company,a.scope)){dialog.dismiss();return;}
            String note=evidence.getText().toString().trim();
            if(note.isEmpty()){evidence.setError(t(R.string.identity_evidence));return;}
            a.identityEvidence=note;a.identityDate=java.time.Instant.now().toString();dialog.dismiss();
        });
    }
    private void linkObservation(Asset a){
        final int expected=scopeRevision;
        java.util.ArrayList<Asset> targets=new java.util.ArrayList<>();
        for(Asset b:scopedRecords())if(verifiedIdentity(b))targets.add(b);
        String[] options=new String[targets.size()+1];options[0]=t(R.string.record_unlinked);int selected=0;
        for(int i=0;i<targets.size();i++){options[i+1]=targets.get(i).name;if(targets.get(i).id.equals(a.linkedAsset))selected=i+1;}
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(18),dp(10),dp(18),dp(10));
        TextView notice=new TextView(this);notice.setText(networkDetails(a)+"\n\n"+t(R.string.identity_link_notice));panel.addView(notice);
        Spinner target=formSpinner(panel,R.string.identity_target,options,selected);
        EditText evidence=formField(panel,R.string.identity_evidence,a.linkEvidence,500);
        ScrollView scroll=new ScrollView(this);scroll.addView(panel);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(R.string.identity_title).setView(scroll).setNegativeButton(android.R.string.cancel,null)
            .setPositiveButton(R.string.language_apply,null).create();dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            if(expected!=scopeRevision||!records.contains(a)||!sameScope(a.company,a.scope)){dialog.dismiss();return;}
            int i=target.getSelectedItemPosition();
            if(i==0){a.linkedAsset="";a.linkEvidence="";dialog.dismiss();return;}
            Asset b=targets.get(i-1);String note=evidence.getText().toString().trim();
            if(note.isEmpty()){evidence.setError(t(R.string.identity_evidence));return;}
            if(!records.contains(b)||!sameScope(b.company,b.scope)||!verifiedIdentity(b)){dialog.dismiss();return;}
            a.linkedAsset=b.id;a.linkEvidence=note;dialog.dismiss();
        });
    }
    // Stable control/category order from the bundled arrays. These are review-context
    // mappings, not proof that a particular asset or advisory violates a control.
    private static final int[][] CONTROL_CONTEXT={
        {4,5,8},{6,2,3},{4,5,3,6},{5,8},{4,6},{4,5,3},{10},{11,1,5},
        {0,1,2,3,4,5,6,7,8,9,10,11},{11,10},{4,5,3},{3,8},{0,1,2,3,4,5,6,7,8,9,10,11},
        {0},{0,6},{0},{1},{2},{6},{7},{3},{9},{8},{8,5},
        {0,1,2,3,4,5,6,7,8,9,10,11},{11},{11},{6,7,11},{4,5,8},{10,11}
    };
    private boolean correlationAvailable(){
        return validScope()&&cleanScope()&&controls.length==CONTROL_CONTEXT.length&&assetCategories.length==12;
    }
    private boolean contextContains(int control,int category){
        for(int c:CONTROL_CONTEXT[control])if(c==category)return true;
        return false;
    }
    private String correlationText(int index,boolean detail){
        StringBuilder out=new StringBuilder();
        out.append(index+1).append(". ").append(controls[index]).append("\n")
            .append(t(R.string.corr_declared)).append(": ").append(statuses[index].getSelectedItem()).append("\n");
        boolean notes=ReviewIndex.hasNote(evidence[index].getText());
        out.append(t(R.string.corr_note)).append(": ").append(t(notes?R.string.authorization_yes:R.string.authorization_no)).append("\n");
        if(statuses[index].getSelectedItemPosition()==1&&!notes)out.append(t(R.string.corr_pass_note)).append("\n");
        int mappedAssets=0,osv=0,nvd=0,lookups=0,partial=0,confirmed=0,pending=0,unlinked=0;
        java.util.Set<String> ids=new java.util.HashSet<>();
        java.util.ArrayList<Asset> list=scopedRecords();
        StringBuilder categories=new StringBuilder(),assetDetail=new StringBuilder(),findingDetail=new StringBuilder();
        AutoAuditRun batch=autoAuditCurrent(autoAuditLast)?autoAuditLast:null;
        java.util.Map<String,AutoAsset> batchRows=new java.util.HashMap<>();
        if(batch!=null)for(AutoAsset row:batch.rows)batchRows.put(row.id,row);
        for(int category:CONTROL_CONTEXT[index]){
            if(detail)categories.append(assetCategories[category]).append(": ").append(assetStates[category].getSelectedItem()).append("\n");
        }
        for(Asset a:list)if(contextContains(index,a.category)){
            ids.add(a.id);mappedAssets++;
            OsvClient.Result o=osvResults.get(a.id);NvdClient.Result n=nvdResults.get(a.id);
            AutoAsset row=batchRows.get(a.id);
            // Prefer a returned batch result, without duplicating manual source counts.
            if(row!=null){if(row.osvResult!=null)o=row.osvResult;if(row.nvdResult!=null)n=row.nvdResult;}
            if(o!=null){osv+=o.entries.size();lookups++;if(o.partial)partial++;}
            if(n!=null){nvd+=n.entries.size();lookups++;if(n.partial)partial++;}
            if(detail)assetDetail.append(a.name).append(" | ").append(assetCategories[a.category]).append(" | ")
                .append(a.networkRole.isEmpty()?t(verifiedIdentity(a)?R.string.identity_verified:R.string.identity_pending):networkRole(a.networkRole))
                .append(" | OSV: ").append(o==null?"—":o.entries.size()+" (UTC: "+o.checked+")")
                .append(" | NVD: ").append(n==null?"—":n.entries.size()+" (UTC: "+n.checked+")").append("\n");
        }
        if(imported!=null&&sameScope(importedCompany,importedScope)){
            for(EvidenceImport.Finding f:imported.findings){
                if(f.review==3||f.review==2&&f.remediation==3)continue;
                if(f.assetId.isEmpty()||!ids.contains(f.assetId)){
                    // Only the cross-cutting vulnerability/patch controls receive an
                    // unlinked finding count, and it is not included in linked totals.
                    if((index==8||index==24)&&f.assetId.isEmpty())unlinked++;
                    continue;
                }
                if(f.review==2)confirmed++;else pending++;
                if(detail)findingDetail.append(reviewLabels[f.review]).append(" | ").append(f.title)
                    .append(" | ").append(linkedName(f.assetId)).append("\n");
            }
        }
        out.append(getString(R.string.corr_counts,mappedAssets,osv,nvd,lookups,partial)).append("\n")
            .append(getString(R.string.corr_findings,confirmed,pending,unlinked)).append("\n");
        if(detail){
            out.append("\n").append(t(R.string.enterprise_inventory)).append("\n").append(categories);
            if(assetDetail.length()>0)out.append("\n").append(t(R.string.record_title)).append("\n").append(assetDetail);
            if(findingDetail.length()>0)out.append("\n").append(t(R.string.import_title)).append("\n").append(findingDetail);
            if(index==22&&!observation.isEmpty()&&permission.isChecked())
                out.append("\n").append(t(R.string.corr_https)).append("\n").append(observation).append("\n");
        }
        if(mappedAssets==0)out.append(t(R.string.corr_no_assets)).append("\n");
        if(lookups==0)out.append(t(R.string.corr_no_lookup)).append("\n");
        return out.toString();
    }
    private void correlateEvidence(){
        if(!correlationAvailable()){info(R.string.corr_title,t(R.string.corr_scope));return;}
        String[] items=new String[controls.length];
        for(int i=0;i<items.length;i++)items[i]=(i+1)+". "+controls[i]+" — "+statuses[i].getSelectedItem();
        new AlertDialog.Builder(this).setTitle(R.string.corr_title).setItems(items,(d,i)->{
            if(correlationAvailable())info(R.string.corr_title,t(R.string.corr_notice)+"\n\n"+correlationText(i,true));
        }).setNegativeButton(android.R.string.cancel,null).show();
    }
    private void appendCorrelation(StringBuilder report){
        if(!correlationAvailable())return;
        report.append("\n\n").append(t(R.string.corr_title)).append("\n").append(t(R.string.corr_notice)).append("\n");
        for(int i=0;i<controls.length;i++)report.append("\n").append(correlationText(i,false));
    }
    private static final class PriorityRow{
        final EvidenceImport.Finding finding;final Asset asset;final RemediationPriority.Rank rank;
        PriorityRow(EvidenceImport.Finding finding,Asset asset,RemediationPriority.Rank rank){this.finding=finding;this.asset=asset;this.rank=rank;}
    }
    private java.util.List<PriorityRow> priorityRows(java.time.LocalDate today){
        java.util.List<PriorityRow> rows=new java.util.ArrayList<>();
        if(!validScope()||!cleanScope()||imported==null||!sameScope(importedCompany,importedScope))return rows;
        java.util.Map<String,Asset> byId=new java.util.HashMap<>();
        for(Asset a:scopedRecords())byId.put(a.id,a);
        for(EvidenceImport.Finding f:imported.findings)if(RemediationPriority.eligible(f.review,f.remediation)){
            Asset linked=byId.get(f.assetId),business=linked;
            if(linked!=null&&!linked.networkRole.isEmpty())business=verifiedTarget(linked);
            // Do not infer business criticality from an unverified network observation.
            int criticality=business==null?0:business.criticality;
            rows.add(new PriorityRow(f,business,new RemediationPriority.Rank(f.severity,criticality,f.due,f.remediation,today)));
        }
        rows.sort((a,b)->a.rank.compareTo(b.rank));return rows;
    }
    private int deadlineLabel(int deadline){
        switch(deadline){
            case RemediationPriority.OVERDUE:return R.string.priority_overdue;
            case RemediationPriority.TODAY:return R.string.priority_today;
            case RemediationPriority.UPCOMING:return R.string.priority_upcoming;
            case RemediationPriority.INVALID_DATE:return R.string.priority_invalid;
            default:return R.string.priority_no_due;
        }
    }
    private String priorityRowText(PriorityRow row){
        EvidenceImport.Finding f=row.finding;
        return f.title+"\n"+t(R.string.import_severity)+": "+severityLabels[f.severity]+" | "+t(R.string.record_criticality)+": "+criticalities[row.rank.criticality]+
            "\n"+t(R.string.record_link)+": "+linkedName(f.assetId)+
            (row.asset!=null&&!row.asset.id.equals(f.assetId)?" → "+row.asset.name:"")+
            "\n"+t(R.string.fix_state)+": "+remediationStates[f.remediation]+
            " | "+t(deadlineLabel(row.rank.deadline))+(f.due.isEmpty()?"":" ("+f.due+")")+
            "\n"+t(R.string.record_owner)+": "+(f.responsible.trim().isEmpty()?t(R.string.priority_missing):f.responsible)+
            "\n"+t(R.string.fix_action)+": "+(f.action.trim().isEmpty()?t(R.string.priority_missing):f.action);
    }
    private void priorityQueue(){
        if(!validScope()||!cleanScope()){info(R.string.priority_title,t(R.string.corr_scope));return;}
        if(!hasScopedFindings()){info(R.string.priority_title,t(R.string.import_empty));return;}
        java.time.LocalDate today=java.time.LocalDate.now();
        java.util.List<PriorityRow> rows=priorityRows(today);
        if(rows.isEmpty()){info(R.string.priority_title,t(R.string.priority_empty));return;}
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(18),dp(10),dp(18),dp(10));
        TextView notice=new TextView(this);notice.setText(t(R.string.priority_notice)+"\n"+today);infoPanel(notice);panel.addView(notice);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(R.string.priority_title).setPositiveButton(android.R.string.ok,null).create();
        int expected=scopeRevision;EvidenceImport.Batch batch=imported;
        int n=0;
        for(PriorityRow row:rows){
            TextView detail=new TextView(this);detail.setText((++n)+". "+priorityRowText(row));infoPanel(detail);panel.addView(detail);
            aiButton(panel,R.string.import_review,v->{
                if(expected!=scopeRevision||imported!=batch||!sameScope(importedCompany,importedScope))return;
                dialog.dismiss();reviewFinding(row.finding);
            });
        }
        ScrollView scroll=new ScrollView(this);scroll.addView(panel);dialog.setView(scroll);dialog.show();
    }
    private void appendPriorities(StringBuilder report){
        if(!validScope()||!cleanScope()||!hasScopedFindings())return;
        java.time.LocalDate today=java.time.LocalDate.now();
        report.append("\n\n").append(t(R.string.priority_title)).append("\n").append(t(R.string.priority_notice)).append("\n").append(today).append("\n");
        java.util.List<PriorityRow> rows=priorityRows(today);
        if(rows.isEmpty()){report.append(t(R.string.priority_empty)).append("\n");return;}
        int n=0;for(PriorityRow row:rows)report.append("\n").append(++n).append(". ").append(priorityRowText(row)).append("\n");
    }
    private String dashboardText(){
        if(!validScope())return t(R.string.import_auth);
        int manual=0,verified=0,observed=0,linked=0,osv=0,nvd=0,osvLookups=0,nvdLookups=0,partial=0;
        java.util.ArrayList<Asset> list=scopedRecords();
        for(Asset a:list){
            if(a.networkRole.isEmpty()){manual++;if(verifiedIdentity(a))verified++;}
            else{observed++;if(verifiedTarget(a)!=null)linked++;}
            OsvClient.Result o=osvResults.get(a.id);if(o!=null){osvLookups++;osv+=o.entries.size();if(o.partial)partial++;}
            NvdClient.Result n=nvdResults.get(a.id);if(n!=null){nvdLookups++;nvd+=n.entries.size();if(n.partial)partial++;}
        }
        StringBuilder text=new StringBuilder(t(R.string.risk_notice)).append("\n\n")
            .append(getString(R.string.identity_totals,verified,manual,linked,observed)).append("\n\n");
        text.append(t(R.string.checklist)).append("\n");
        int[] counts=new int[stateLabels.length];
        for(Spinner sp:statuses){int i=sp.getSelectedItemPosition();if(i>=0&&i<counts.length)counts[i]++;}
        for(int i=0;i<counts.length;i++)text.append(stateLabels[i]).append(": ").append(counts[i]).append("\n");
        text.append("\n").append(getString(R.string.risk_candidates,osv,osvLookups,nvd,nvdLookups,partial)).append("\n\n");
        text.append(t(R.string.risk_confirmed)).append("\n");
        if(imported==null){text.append(t(R.string.import_empty));return text.toString();}
        if(!sameScope(importedCompany,importedScope)){text.append(t(R.string.import_scope_mismatch));return text.toString();}
        int[] active=new int[severityLabels.length];int[] pending=new int[reviewLabels.length];int closed=0;
        for(EvidenceImport.Finding f:imported.findings){
            if(f.review==2){if(f.remediation==3)closed++;else active[f.severity]++;}
            else pending[f.review]++;
        }
        for(int i=1;i<active.length;i++)text.append(severityLabels[i]).append(": ").append(active[i]).append("\n");
        text.append(severityLabels[0]).append(": ").append(active[0]).append("\n")
            .append(remediationStates[3]).append(": ").append(closed).append("\n");
        for(int i=0;i<pending.length;i++)if(i!=2)text.append(reviewLabels[i]).append(": ").append(pending[i]).append("\n");
        return text.toString();
    }
    private int[] activePriorities(){
        int[] counts=new int[severityLabels.length];
        if(validScope()&&imported!=null&&sameScope(importedCompany,importedScope))
            for(EvidenceImport.Finding f:imported.findings)if(f.review==2&&f.remediation!=3)counts[f.severity]++;
        return counts;
    }
    private boolean hasScopedFindings(){return validScope()&&imported!=null&&sameScope(importedCompany,importedScope);}
    private void riskDashboard(){
        if(!validScope()){info(R.string.risk_title,t(R.string.import_auth));return;}
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(18),dp(10),dp(18),dp(10));
        TextView heading=new TextView(this);heading.setText(R.string.risk_confirmed);heading.setTextSize(18);heading.setTextColor(NAVY);bold(heading);accessibleHeading(heading);panel.addView(heading);
        if(hasScopedFindings()){
            int[] counts=activePriorities();int max=1;for(int n:counts)max=Math.max(max,n);
            int[] colors={0xff657588,0xff8b1e3f,0xffc93737,0xffc46a15,0xff9a7800,0xff397a9e};
            for(int k=0;k<counts.length;k++){
                int i=(k+1)%counts.length;
                TextView caption=new TextView(this);caption.setText(severityLabels[i]+": "+counts[i]);caption.setTextColor(INK);bold(caption);caption.setPadding(0,dp(8),0,dp(2));panel.addView(caption);
                ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(max);bar.setProgress(counts[i]);
                bar.setProgressTintList(android.content.res.ColorStateList.valueOf(colors[i%colors.length]));
                bar.setContentDescription(severityLabels[i]+": "+counts[i]);panel.addView(bar,new LinearLayout.LayoutParams(-1,dp(16)));
            }
        }
        TextView details=new TextView(this);details.setText(dashboardText());details.setTextIsSelectable(true);infoPanel(details);panel.addView(details);
        ScrollView scroll=new ScrollView(this);scroll.addView(panel);
        new AlertDialog.Builder(this).setTitle((demo()?"DEMO · ":"")+t(R.string.risk_title)).setView(scroll).setPositiveButton(android.R.string.ok,null).show();
    }
    private void manageRecords(){
        if(!validScope()){info(R.string.record_title,t(R.string.import_auth));return;}
        java.util.ArrayList<Asset> list=scopedRecords();
        String[] items=new String[list.size()+1];items[0]=t(R.string.record_add);
        for(int i=0;i<list.size();i++){Asset a=list.get(i);items[i+1]=a.name+" · "+assetCategories[a.category]+" · "+criticalities[a.criticality]+(a.networkRole.isEmpty()?"":"\n"+networkRole(a.networkRole)+" · "+a.networkAddresses);}
        new AlertDialog.Builder(this).setTitle(R.string.record_title).setItems(items,(d,i)->{if(i==0)editRecord(null);else editRecord(list.get(i-1));})
            .setNegativeButton(android.R.string.cancel,null).show();
    }
    private void editRecord(Asset existing){
        if(!validScope())return;
        if(existing==null&&records.size()>=100){info(R.string.record_title,t(R.string.record_limit));return;}
        Asset a=existing==null?new Asset(company.getText().toString(),scope.getText().toString()):existing;
        if(!sameScope(a.company,a.scope))return;
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(18),dp(10),dp(18),dp(10));
        if(!a.networkRole.isEmpty()){TextView observed=new TextView(this);observed.setText(networkDetails(a));observed.setTextIsSelectable(true);panel.addView(observed);}
        if(!a.sbomHash.isEmpty()){TextView provenance=new TextView(this);provenance.setText(sbomDetails(a));provenance.setTextIsSelectable(true);panel.addView(provenance);}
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
            for(Asset other:records)if(a.id.equals(other.linkedAsset)){info(R.string.identity_title,t(R.string.identity_revoke_notice));return;}
            if(imported!=null)for(EvidenceImport.Finding f:imported.findings)if(a.id.equals(f.assetId)){info(R.string.record_title,t(R.string.record_linked));return;}
            new AlertDialog.Builder(this).setMessage(R.string.record_delete_confirm).setNegativeButton(android.R.string.cancel,null)
                .setPositiveButton(R.string.language_apply,(x,y)->{if(sameScope(a.company,a.scope)){records.remove(a);osvResults.remove(a.id);nvdResults.remove(a.id);updateRecords();}}).show();
        });
        AlertDialog dialog=builder.create();dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            if(!sameScope(a.company,a.scope)){dialog.dismiss();return;}
            String key=name.getText().toString().trim();
            if(key.isEmpty()){name.setError(t(R.string.record_name));return;}
            for(Asset other:scopedRecords())if(other!=a&&other.name.equalsIgnoreCase(key)){name.setError(t(R.string.record_duplicate));return;}
            String newProduct=product.getText().toString().trim(),newVersion=version.getText().toString().trim();
            if(!a.product.equals(newProduct)||!a.version.equals(newVersion)){osvResults.remove(a.id);nvdResults.remove(a.id);a.nvdCpe="";if(!a.product.equals(newProduct))a.osvPackage="";}
            if(!a.name.equals(key)||a.category!=category.getSelectedItemPosition()||!a.product.equals(newProduct)||!a.version.equals(newVersion)){
                a.identityEvidence="";a.identityDate="";clearIdentityLinks(a);a.linkedAsset="";a.linkEvidence="";
            }
            a.name=key;a.category=category.getSelectedItemPosition();a.product=newProduct;a.version=newVersion;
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
        for(Asset a:scopedRecords()){report.append(a.name).append(" | ").append(assetCategories[a.category]).append(" | ").append(criticalities[a.criticality]).append("\n")
            .append(t(R.string.record_product)).append(": ").append(a.product).append(" | ").append(t(R.string.record_version)).append(": ").append(a.version).append(" | ").append(t(R.string.record_owner)).append(": ").append(a.owner).append("\n");
            if(!a.networkRole.isEmpty()){
                report.append(networkDetails(a)).append("\n");Asset target=verifiedTarget(a);
                report.append(t(R.string.identity_target)).append(": ").append(target==null?t(R.string.record_unlinked):target.name).append("\n");
                if(target!=null)report.append(t(R.string.identity_evidence)).append(": ").append(a.linkEvidence).append("\n");
            }else{
                report.append(t(verifiedIdentity(a)?R.string.identity_verified:R.string.identity_pending)).append("\n");
                if(verifiedIdentity(a))report.append(a.identityDate).append(" | ").append(a.identityEvidence).append("\n");
            }
            if(!a.sbomHash.isEmpty())report.append(sbomDetails(a)).append("\n");
            OsvClient.Result r=osvResults.get(a.id);if(r!=null)report.append(osvText(r));
            NvdClient.Result n=nvdResults.get(a.id);if(n!=null)report.append(nvdText(n));
        }
    }
    private int collectorForegroundRevision=0;
    private EditText pairingField(LinearLayout panel,int label,int max,boolean secret){
        TextView heading=new TextView(this);heading.setText(label);heading.setTextColor(NAVY);bold(heading);panel.addView(heading);
        EditText e=new EditText(this);e.setSaveEnabled(false);e.setSingleLine(true);styleField(e);
        e.setInputType(android.text.InputType.TYPE_CLASS_TEXT|(secret?android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD:android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS));
        e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        e.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(max)});
        e.setContentDescription(t(label));panel.addView(e);return e;
    }
    private void connectCollector(){
        if(worksheetBusy()){info(R.string.collector_title,t(R.string.vault_busy));return;}
        if(!validScope()||!cleanScope()){info(R.string.collector_title,t(R.string.corr_scope));return;}
        final int rev=scopeRevision,fg=collectorForegroundRevision;
        final String c=company.getText().toString(),s=scope.getText().toString();
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(18),dp(10),dp(18),dp(10));
        TextView notice=new TextView(this);notice.setText(R.string.collector_notice);panel.addView(notice);
        EditText host=pairingField(panel,R.string.collector_ip,15,false);
        EditText pin=pairingField(panel,R.string.collector_pin,64,false);
        EditText token=pairingField(panel,R.string.collector_token,64,true);
        ScrollView scroll=new ScrollView(this);scroll.addView(panel);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(R.string.collector_title).setView(scroll)
            .setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.collector_connect,null).create();dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            if(rev!=scopeRevision||fg!=collectorForegroundRevision||!sameScope(c,s)||!cleanScope()||worksheetBusy()||!guidanceForeground){dialog.dismiss();return;}
            String ip=host.getText().toString().trim(),fingerprint=pin.getText().toString().trim(),code=token.getText().toString().trim();
            if(!CollectorLink.privateIpv4(ip)){host.setError(t(R.string.collector_invalid));return;}
            if(!CollectorLink.hex64(fingerprint)){pin.setError(t(R.string.collector_invalid));return;}
            if(!CollectorLink.hex64(code)){token.setError(t(R.string.collector_invalid));return;}
            token.setText("");dialog.dismiss();importing=true;
            AlertDialog progress=new AlertDialog.Builder(this).setTitle(R.string.collector_title).setMessage(R.string.collector_running).setCancelable(false).create();progress.show();
            evidenceExecutor.execute(()->{
                SbomImport.Batch batch=null;
                try{batch=SbomImport.parse(new java.io.ByteArrayInputStream(CollectorLink.fetch(ip,fingerprint,code)));}catch(Exception ignored){}
                final SbomImport.Batch received=batch;
                runOnUiThread(()->{
                    if(!alive())return;
                    importing=false;progress.dismiss();
                    if(rev!=scopeRevision||fg!=collectorForegroundRevision||!guidanceForeground||!sameScope(c,s)||!cleanScope())return;
                    if(received==null){info(R.string.collector_title,t(R.string.collector_error));return;}
                    previewSbom(received,c,s,rev);
                });
            });
        });
        dialog.setOnDismissListener(d->token.setText(""));
    }
    private static final int PICK_SBOM=412;
    private void chooseSbom(){
        if(worksheetBusy()){info(R.string.sbom_title,t(R.string.vault_busy));return;}
        if(!validScope()||!cleanScope()){info(R.string.sbom_title,t(R.string.corr_scope));return;}
        new AlertDialog.Builder(this).setTitle(R.string.sbom_title).setMessage(R.string.sbom_notice)
            .setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.sbom_choose,(d,w)->{
                if(!validScope()||!cleanScope()||worksheetBusy())return;
                try{
                    Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                        .putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"application/json","text/plain","application/octet-stream"});
                    startActivityForResult(i,PICK_SBOM);
                }catch(Exception e){info(R.string.sbom_title,t(R.string.import_error));}
            }).show();
    }
    private void receiveSbom(int resultCode,Intent data){
        if(resultCode!=RESULT_OK||data==null||data.getData()==null||worksheetBusy())return;
        if(!validScope()||!cleanScope()){info(R.string.sbom_title,t(R.string.corr_scope));return;}
        final Uri uri=data.getData();final int rev=scopeRevision;
        final String c=company.getText().toString(),s=scope.getText().toString();
        importing=true;
        evidenceExecutor.execute(()->{
            try(java.io.InputStream in=getContentResolver().openInputStream(uri)){
                if(in==null)throw new java.io.IOException();
                SbomImport.Batch batch=SbomImport.parse(in);
                runOnUiThread(()->{
                    if(!alive())return;importing=false;
                    if(rev!=scopeRevision||!sameScope(c,s)||!cleanScope())return;
                    previewSbom(batch,c,s,rev);
                });
            }catch(Exception e){runOnUiThread(()->{if(alive()){importing=false;info(R.string.sbom_title,t(R.string.sbom_error));}});}
        });
    }
    private boolean alreadyImported(String hash,int index){
        for(Asset a:scopedRecords())if(hash.equals(a.sbomHash)&&index==a.sbomIndex)return true;
        return false;
    }
    private void previewSbom(SbomImport.Batch batch,String c,String s,int rev){
        java.util.List<SbomImport.Row> rows=new java.util.ArrayList<>();
        int duplicates=0;
        for(SbomImport.Row r:batch.rows){if(alreadyImported(batch.hash,r.index))duplicates++;else rows.add(r);}
        int room=100-records.size();
        String summary=getString(R.string.sbom_summary,batch.total,rows.size(),batch.skipped,batch.unmapped,duplicates,room)+"\nCycloneDX "+batch.spec+"\nSHA-256: "+batch.hash+"\n\n"+t(R.string.sbom_notice);
        if(rows.isEmpty()||room<=0){info(R.string.sbom_title,summary);return;}
        // Do not silently drop overflow. All supported rows are selectable; the existing cap remains.
        String[] labels=new String[rows.size()];boolean[] selected=new boolean[rows.size()];
        for(int i=0;i<rows.size();i++){
            SbomImport.Row r=rows.get(i);
            labels[i]=r.product+" | "+(r.version.isEmpty()?t(R.string.priority_missing):r.version)
                +(r.mapping==null?"":"\n"+r.mapping.ecosystem+": "+r.mapping.pkg)+(r.cpe.isEmpty()?"":"\n"+r.cpe)
                +(r.mapping==null&&r.cpe.isEmpty()?"\n"+t(R.string.sbom_unmapped):"");
            selected[i]=rows.size()<=room;
        }
        AlertDialog picker=new AlertDialog.Builder(this).setTitle(R.string.sbom_title)
            .setMultiChoiceItems(labels,selected,(d,i,on)->selected[i]=on)
            .setNegativeButton(android.R.string.cancel,null).setNeutralButton(R.string.auto_summary,null)
            .setPositiveButton(R.string.net_import,null).create();showWorksheetDialog(picker);
        picker.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->info(R.string.sbom_title,summary));
        picker.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            if(rev!=scopeRevision||!sameScope(c,s)||!cleanScope()||worksheetBusy()){picker.dismiss();return;}
            java.util.List<SbomImport.Row> chosen=new java.util.ArrayList<>();
            for(int i=0;i<selected.length;i++)if(selected[i]&&!alreadyImported(batch.hash,rows.get(i).index))chosen.add(rows.get(i));
            if(chosen.isEmpty()||records.size()+chosen.size()>100){info(R.string.sbom_title,t(R.string.record_limit));return;}
            picker.dismiss();
            showWorksheetDialog(new AlertDialog.Builder(this).setTitle(R.string.sbom_title).setMessage(summary+"\n\n"+getString(R.string.sbom_confirm,chosen.size()))
                .setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.net_import,(d,w)->{
                    if(rev!=scopeRevision||!sameScope(c,s)||!cleanScope()||worksheetBusy()||records.size()+chosen.size()>100)return;
                    for(SbomImport.Row r:chosen)if(alreadyImported(batch.hash,r.index))return;
                    String utc=java.time.Instant.now().toString();
                    for(SbomImport.Row r:chosen){
                        Asset a=new Asset(c,s);a.name="SBOM-"+batch.hash.substring(0,12)+"-"+(r.index+1);
                        // Preserve the worksheet's unique-name convention, even on a prefix collision.
                        boolean collision=false;for(Asset old:records)if(old.name.equalsIgnoreCase(a.name)){collision=true;break;}
                        if(collision)a.name="SBOM-"+java.util.UUID.randomUUID();
                        a.product=r.product;a.version=r.version;a.category=8;a.criticality=0;
                        a.sbomHash=batch.hash;a.sbomIndex=r.index;a.sbomImported=utc;a.nvdCpe=r.cpe;
                        if(r.mapping!=null){
                            int eco=java.util.Arrays.asList(OsvClient.ECOSYSTEMS).indexOf(r.mapping.ecosystem);
                            if(eco>=0){a.osvEcosystem=eco;a.osvPackage=r.mapping.pkg;}
                        }
                        records.add(a);
                    }
                    autoAuditLast=null;updateRecords();
                    showWorksheetDialog(new AlertDialog.Builder(this).setTitle(R.string.sbom_title).setMessage(getString(R.string.sbom_added,chosen.size()))
                        .setNegativeButton(android.R.string.ok,null).setPositiveButton(R.string.auto_title,(x,y)->automaticAudit()).create());
                }).create());
        });
        AlertDialog overview=new AlertDialog.Builder(this).setTitle(R.string.sbom_title).setMessage(summary).setPositiveButton(android.R.string.ok,null).create();
        overview.setOnDismissListener(d->{if(picker.isShowing())worksheetDialog=new java.lang.ref.WeakReference<>(picker);});
        showWorksheetDialog(overview);
    }
    private String sbomDetails(Asset a){
        return a.sbomHash.isEmpty()?"":t(R.string.sbom_origin)+"\nSHA-256: "+a.sbomHash+" | #"+(a.sbomIndex+1)+" | UTC: "+a.sbomImported;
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
        if(request==DEMO_PROFILE){
            if(!demo()&&resultCode==RESULT_OK&&data!=null)confirmDemoProfile(data);
            return;
        }
        if(request==CREATE_PDF){pdfDestination(resultCode,data);return;}
        if(request==PICK_SBOM){receiveSbom(resultCode,data);return;}
        if(request==PICK_ARCHIVE){receiveArchiveFolder(resultCode,data);return;}
        if(request==PICK_RECOVERY){receiveRecovery(resultCode,data);return;}
        if(request==CREATE_PORTABLE){portableDestination(resultCode,data);return;}
        if(request==PICK_PORTABLE){portableSource(resultCode,data);return;}
        if(request==PICK_BUNDLE){bundleSource(resultCode,data);return;}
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
        Spinner sev=formSpinner(panel,R.string.import_severity,severityLabels,f.severity);
        Spinner status=formSpinner(panel,R.string.import_review_status,reviewLabels,f.review);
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
    private final ExecutorService localAiExecutor=Executors.newSingleThreadExecutor();
    private java.util.List<LocalAi.Model> localModels=new java.util.ArrayList<>();
    private boolean localAiBusy=false;
    private String catalogEndpoint="";
    private android.content.SharedPreferences localAiPrefs(){return getSharedPreferences("local_ai",MODE_PRIVATE);}
    private String localEndpoint(){return localAiPrefs().getString("endpoint","");}
    private String localPreference(){return localAiPrefs().getString("model","auto");}
    private void localAiSettings(){
        if(localAiBusy){info(R.string.local_ai_title,t(R.string.local_ai_busy));return;}
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(18),dp(10),dp(18),dp(10));
        EditText url=formField(panel,R.string.local_ai_endpoint,localEndpoint(),300);
        CheckBox attestation=new CheckBox(this);attestation.setText(R.string.local_ai_attest);
        attestation.setChecked(localAiPrefs().getBoolean("attested",false));addFieldHelp(panel,attestation,t(R.string.local_ai_attest),fieldHelpIndex(R.string.local_ai_attest),null);
        String[] names=new String[localModels.size()+1];names[0]=t(R.string.local_ai_auto);
        int selected=0;for(int i=0;i<localModels.size();i++){names[i+1]=localModels.get(i).name;if(names[i+1].equals(localPreference()))selected=i+1;}
        Spinner model=formSpinner(panel,R.string.local_ai_model,names,selected);
        Button refresh=new Button(this);refresh.setAllCaps(false);refresh.setText(R.string.local_ai_refresh);styleButton(refresh,R.string.local_ai_refresh);panel.addView(refresh,verticalParams(4,4));
        TextView status=new TextView(this);status.setText(catalogEndpoint.equals(localEndpoint())?getString(R.string.local_ai_count,localModels.size()):t(R.string.local_ai_unavailable));panel.addView(status);
        ScrollView scroll=new ScrollView(this);scroll.addView(panel);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(R.string.local_ai_title).setView(scroll).setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.language_apply,null).create();dialog.show();
        View.OnClickListener save=v->{
            try{
                String next=url.getText().toString().trim();if(!next.isEmpty())next=LocalAi.endpoint(next);
                if(!next.isEmpty()&&!attestation.isChecked()){info(R.string.local_ai_title,t(R.string.local_ai_attest));return;}
                boolean changed=!next.equals(localEndpoint());
                String pref=changed||model.getSelectedItemPosition()==0?"auto":names[model.getSelectedItemPosition()];
                localAiPrefs().edit().putString("endpoint",next).putBoolean("attested",!next.isEmpty()&&attestation.isChecked()).putString("model",pref).apply();archiveConfiguration(false);
                if(changed){localModels.clear();catalogEndpoint="";}
                dialog.dismiss();
                if(v==refresh)refreshLocalModels(true);
            }catch(Exception e){url.setError(t(R.string.local_ai_endpoint));}
        };
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(save);refresh.setOnClickListener(save);
    }
    private void refreshLocalModels(boolean reopen){
        if(localAiBusy)return;
        final String base=localEndpoint();
        if(base.isEmpty()||!localAiPrefs().getBoolean("attested",false)){info(R.string.local_ai_title,t(R.string.local_ai_unavailable));return;}
        localAiBusy=true;
        localAiExecutor.execute(()->{
            try{
                java.util.List<LocalAi.Model> list=LocalAi.models(base);
                runOnUiThread(()->{if(!alive())return;localAiBusy=false;
                    if(!base.equals(localEndpoint()))return;
                    localModels=list;catalogEndpoint=base;
                    if(!"auto".equals(localPreference())&&LocalAi.select(list,localPreference())==null)localAiPrefs().edit().putString("model","auto").apply();
                    if(reopen)localAiSettings();
                });
            }catch(Exception e){runOnUiThread(()->{if(alive()){localAiBusy=false;localModels.clear();catalogEndpoint="";info(R.string.local_ai_title,t(R.string.local_ai_error));}});}
        });
    }
    /** Foreground-only generic guidance, deliberately separate from actual audit findings. */
    static final class GuidanceRun {
        final boolean chat,automatic;
        final String language,endpoint,preference,company,scope,domain;
        final String[] titles,answers,models,dates;
        final LocalAi.Model localModel;
        String chatModelId="",chatModelName="";
        boolean checkpoint,saving;
        int next=0;
        boolean paused=true,requesting=false,failed=false,stopped=false,restored=false,limitReached=false;
        GuidanceRun(boolean chat,boolean automatic,String language,String endpoint,String preference,String[] titles,LocalAi.Model localModel,String company,String scope,String domain){
            this.chat=chat;this.automatic=automatic;this.language=language;this.endpoint=endpoint;this.preference=preference;
            this.company=company;this.scope=scope;this.domain=domain;
            this.titles=titles.clone();this.answers=new String[titles.length];this.models=new String[titles.length];this.dates=new String[titles.length];this.localModel=localModel;
        }
    }
    private static final int GUIDANCE_MAX_BYTES=300000;
    private GuidanceRun guidance;
    private boolean guidanceMatches(GuidanceRun r){
        return r.company.equals(company.getText().toString())&&r.scope.equals(scope.getText().toString())&&r.domain.equals(domain.getText().toString());
    }
    static org.json.JSONObject encodeGuidance(GuidanceRun r)throws org.json.JSONException{
        return encodeGuidance(r,r.next);
    }
    private static org.json.JSONObject encodeGuidance(GuidanceRun r,int rowCount)throws org.json.JSONException{
        org.json.JSONArray titles=new org.json.JSONArray(),rows=new org.json.JSONArray();
        for(String title:r.titles)titles.put(title);
        for(int i=0;i<rowCount;i++)rows.put(new org.json.JSONObject().put("index",i).put("answer",r.answers[i])
            .put("model",r.models[i]).put("utc",r.dates[i]));
        // No endpoint, token, model preference, account, permission or executable state.
        return new org.json.JSONObject().put("schema",1).put("company",r.company).put("scope",r.scope).put("domain",r.domain)
            .put("chat",r.chat).put("automatic",r.automatic).put("language",r.language).put("titles",titles).put("rows",rows);
    }
    private boolean guidanceFits(GuidanceRun r)throws org.json.JSONException{
        return guidanceFits(r,r.next);
    }
    private boolean guidanceFits(GuidanceRun r,int rowCount)throws org.json.JSONException{
        return encodeGuidance(r,rowCount).toString().getBytes(java.nio.charset.StandardCharsets.UTF_8).length<=GUIDANCE_MAX_BYTES;
    }
    private GuidanceRun decodeGuidance(org.json.JSONObject o,String c,String s,String d)throws java.io.IOException{
        return restoreGuidance(o,c,s,d,controls.length);
    }
    private static String guidanceText(Object value,int max)throws java.io.IOException{
        if(!(value instanceof String text)||text.length()>max||text.trim().isEmpty())
            throw new java.io.IOException("Invalid guidance text");
        return text;
    }
    private static boolean guidanceInteger(Object value,int expected){
        return (value instanceof Integer||value instanceof Long)&&((Number)value).longValue()==expected;
    }
    static GuidanceRun restoreGuidance(org.json.JSONObject o,String c,String s,String d,int count)throws java.io.IOException{
        if(o==null||!guidanceInteger(o.opt("schema"),1)||!c.equals(o.opt("company"))
            ||!s.equals(o.opt("scope"))||!d.equals(o.opt("domain"))
            ||!(o.opt("chat") instanceof Boolean chat)||!(o.opt("automatic") instanceof Boolean automatic))
            throw new java.io.IOException("Invalid guidance metadata");
        String serialized=o.toString();
        if(serialized==null||serialized.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>GUIDANCE_MAX_BYTES)
            throw new java.io.IOException("Guidance size");
        String language=guidanceText(o.opt("language"),16);
        if(!supported(language))throw new java.io.IOException("Guidance language");
        org.json.JSONArray titles=o.optJSONArray("titles"),rows=o.optJSONArray("rows");
        if(titles==null||rows==null||titles.length()!=count||rows.length()==0||rows.length()>count)
            throw new java.io.IOException("Guidance shape");
        String[] names=new String[count];
        for(int i=0;i<count;i++)names[i]=guidanceText(titles.opt(i),500);
        GuidanceRun r=new GuidanceRun(chat,automatic,language,"","",names,null,c,s,d);
        for(int i=0;i<rows.length();i++){
            org.json.JSONObject row=rows.optJSONObject(i);
            if(row==null||!guidanceInteger(row.opt("index"),i))throw new java.io.IOException("Guidance index");
            String date=guidanceText(row.opt("utc"),64);
            try{java.time.Instant.parse(date);}
            catch(java.time.format.DateTimeParseException invalid){throw new java.io.IOException("Guidance timestamp");}
            r.answers[i]=guidanceText(row.opt("answer"),24000);
            r.models[i]=guidanceText(row.opt("model"),250);
            r.dates[i]=date;
        }
        r.next=rows.length();r.restored=true;r.stopped=true;return r;
    }
    private void appendGuidance(StringBuilder report){
        GuidanceRun r=guidance;
        if(r==null||r.next==0||!validScope()||!guidanceMatches(r))return;
        report.append("\n\n").append(t(R.string.guidance_report_title)).append("\n").append(t(R.string.guidance_report_notice)).append("\n")
            .append(r.chat?"ChatGPT":"Ollama").append(" | ").append(t(r.automatic?R.string.guidance_auto:R.string.guidance_manual))
            .append(" | ").append(r.language).append("\n").append(getString(R.string.guidance_progress,r.next,r.titles.length)).append("\n");
        for(int i=0;i<r.next;i++)report.append("\n").append(i+1).append(". ").append(r.titles[i]).append("\n")
            .append(r.models[i]).append(" | UTC: ").append(r.dates[i]).append("\n").append(r.answers[i]).append("\n");
    }
    private AlertDialog guidanceDialog;
    private TextView guidanceStatus;
    private ProgressBar guidanceProgress;
    private Button guidanceAdvance,guidancePause,guidanceStop,guidanceReview;
    private boolean guidanceForeground=false;
    private void checkpointGuidance(GuidanceRun run){
        final String json;
        try{json=encodeGuidance(run).toString();}
        catch(Exception e){run.paused=true;renderGuidance();info(R.string.guidance_title,t(R.string.vault_error));return;}
        run.saving=true;renderGuidance();
        vaultExecutor.execute(()->{
            boolean saved=false;
            try{if(json!=null){vault.saveGuidance(json);saved=true;}}catch(Exception ignored){}
            final boolean ok=saved;
            runOnUiThread(()->{
                if(!alive()||guidance!=run)return;
                run.saving=false;
                if(!ok){run.paused=true;info(R.string.guidance_title,t(R.string.vault_error));}
                renderGuidance();
                if(ok&&run.automatic&&!run.paused&&!run.stopped)guidanceStep(run);
            });
        });
    }
    private void guidanceRecovery(boolean remove){
        final int revision=scopeRevision;
        final String c=company.getText().toString(),s=scope.getText().toString(),d=domain.getText().toString();
        final int count=controls.length;
        vaultExecutor.execute(()->{
            GuidanceRun draft=null;boolean success=false;
            try{
                if(remove)vault.removeGuidance();
                else{
                    String json=vault.readGuidance();
                    if(json!=null)draft=restoreGuidance(new org.json.JSONObject(json),c,s,d,count);
                }
                success=true;
            }catch(Exception ignored){}
            final GuidanceRun recovered=draft;
            final boolean ok=success;
            runOnUiThread(()->{
                if(!alive()||revision!=scopeRevision||guidance!=null||!validScope())return;
                if(!ok){info(R.string.guidance_title,t(R.string.vault_error));return;}
                if(remove){guidanceSettings();return;}
                if(recovered==null){info(R.string.guidance_title,t(R.string.guidance_no_copy));return;}
                if(!guidanceMatches(recovered))return;
                guidance=recovered;showGuidance();
            });
        });
    }
    private void guidanceSettings(){
        if(!validScope()){info(R.string.guidance_title,t(R.string.import_auth));return;}
        if(guidance!=null){
            if(!guidanceMatches(guidance)){info(R.string.guidance_title,t(R.string.guidance_scope_mismatch));return;}
            showGuidance();return;
        }
        if(aiBusy||localAiBusy){info(R.string.guidance_title,t(R.string.vault_busy));return;}
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(18),dp(10),dp(18),dp(10));
        Spinner mode=formSpinner(panel,R.string.guidance_mode,new String[]{t(R.string.guidance_manual),t(R.string.guidance_auto)},0);
        Spinner engine=formSpinner(panel,R.string.guidance_engine,new String[]{"Ollama","ChatGPT"},0);
        TextView note=new TextView(this);note.setText(R.string.guidance_notice);infoPanel(note);panel.addView(note);
        CheckBox checkpoint=new CheckBox(this);checkpoint.setText(R.string.guidance_copy);panel.addView(checkpoint);
        ScrollView scroll=new ScrollView(this);scroll.addView(panel);
        new AlertDialog.Builder(this).setTitle(R.string.guidance_title).setView(scroll).setNegativeButton(android.R.string.cancel,null)
            .setNeutralButton(R.string.guidance_recovery,(dialog,which)->{
                new AlertDialog.Builder(this).setTitle(R.string.guidance_recovery).setMessage(R.string.guidance_copy)
                    .setPositiveButton(R.string.guidance_review,(a,b)->guidanceRecovery(false))
                    .setNegativeButton(android.R.string.cancel,null)
                    .setNeutralButton(R.string.guidance_delete_copy,(a,b)->new AlertDialog.Builder(this)
                        .setMessage(R.string.guidance_delete_copy).setNegativeButton(android.R.string.cancel,null)
                        .setPositiveButton(android.R.string.ok,(x,y)->guidanceRecovery(true)).show()).show();
            })
            .setPositiveButton(R.string.guidance_start,(d,w)->{
                final boolean chat=engine.getSelectedItemPosition()==1,automatic=mode.getSelectedItemPosition()==1;
                if(aiBusy||localAiBusy||guidance!=null)return;
                String endpoint=localEndpoint();
                LocalAi.Model local=chat?null:LocalAi.select(localModels,localPreference());
                if(chat&&!ai.permitted()){aiSettings();return;}
                if(!chat&&(!localAiPrefs().getBoolean("attested",false)||!catalogEndpoint.equals(endpoint)||local==null)){localAiSettings();return;}
                final GuidanceRun run=new GuidanceRun(chat,automatic,effectiveLanguage,endpoint,modelPreference(),controls,local,
                    company.getText().toString(),scope.getText().toString(),domain.getText().toString());
                new AlertDialog.Builder(this).setTitle(R.string.guidance_title).setMessage(t(R.string.guidance_notice)+"\n\n"+
                    (chat?t(R.string.ai_plan):t(R.string.local_ai_consent))+"\n\n"+getString(R.string.guidance_limit,run.titles.length))
                    .setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.guidance_start,(x,y)->{
                        if(guidance!=null||aiBusy||localAiBusy||!validScope()||!guidanceMatches(run))return;
                        run.checkpoint=checkpoint.isChecked();guidance=run;showGuidance();
                        if(run.automatic){run.paused=false;guidanceStep(run);}
                    }).show();
            }).show();
    }
    private void showGuidance(){
        GuidanceRun run=guidance;if(run==null||guidanceDialog!=null)return;
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(18),dp(10),dp(18),dp(10));
        guidanceStatus=new TextView(this);infoPanel(guidanceStatus);panel.addView(guidanceStatus);
        guidanceProgress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        guidanceProgress.setMax(run.titles.length);panel.addView(guidanceProgress,new LinearLayout.LayoutParams(-1,dp(18)));
        guidanceAdvance=aiButton(panel,R.string.guidance_next,v->{
            if(guidance!=run||run.stopped||run.requesting||run.saving)return;
            run.paused=false;run.failed=false;guidanceStep(run);
        });
        guidancePause=aiButton(panel,R.string.guidance_pause,v->{run.paused=true;renderGuidance();});
        guidanceReview=aiButton(panel,R.string.guidance_review,v->{run.paused=true;renderGuidance();reviewGuidance(run);});
        guidanceStop=aiButton(panel,R.string.guidance_stop,v->{
            new AlertDialog.Builder(this).setTitle(R.string.guidance_stop).setMessage(R.string.guidance_stop_notice)
                .setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.guidance_stop,(d,w)->{
                    run.stopped=true;run.paused=true;renderGuidance();
                }).show();
            // Pause before the confirmation, so no additional request starts behind it.
            run.paused=true;renderGuidance();
        });
        aiButton(panel,R.string.guidance_reset,v->{
            run.paused=true;renderGuidance();
            new AlertDialog.Builder(this).setMessage(R.string.guidance_reset_notice).setNegativeButton(android.R.string.cancel,null)
                .setPositiveButton(R.string.guidance_reset,(d,w)->{
                    if(guidance!=run)return;
                    run.stopped=true;guidance=null;
                    if(guidanceDialog!=null)guidanceDialog.dismiss();guidanceSettings();
                }).show();
        });
        ScrollView scroll=new ScrollView(this);scroll.addView(panel);
        guidanceDialog=new AlertDialog.Builder(this).setTitle(R.string.guidance_title).setView(scroll).setPositiveButton(android.R.string.ok,null).create();
        guidanceDialog.setOnDismissListener(d->{run.paused=true;guidanceDialog=null;});
        guidanceDialog.show();renderGuidance();
    }
    private void renderGuidance(){
        GuidanceRun r=guidance;if(r==null||guidanceDialog==null||!guidanceDialog.isShowing())return;
        String state=t(r.restored?R.string.guidance_saved_review:r.limitReached?R.string.guidance_storage_limit:r.next==r.titles.length?R.string.guidance_completed:r.stopped?R.string.guidance_stopped:r.failed?R.string.guidance_failed:
            r.requesting?R.string.guidance_working:r.paused?R.string.guidance_paused:R.string.guidance_ready);
        String model=r.restored?r.models[r.next-1]:r.chat?(r.chatModelName.isEmpty()?"ChatGPT":r.chatModelName):r.localModel.name;
        boolean offline=!r.restored&&GuidanceConnectivity.blocksRequest(r.chat,!r.chat||feedNetworkAvailable());
        if(r.saving)state=t(R.string.guidance_saving);
        guidanceStatus.setText((offline?t(R.string.feed_offline)+"\n":"")+model+" · "+t(r.automatic?R.string.guidance_auto:R.string.guidance_manual)+"\n"+
            getString(R.string.guidance_progress,r.next,r.titles.length)+"\n"+state+
            (r.next<r.titles.length?"\n\n"+(r.next+1)+". "+r.titles[r.next]:""));
        guidanceProgress.setProgress(r.next);
        guidanceAdvance.setText(r.automatic?R.string.guidance_resume:R.string.guidance_next);
        guidanceAdvance.setEnabled(!r.saving&&!offline&&!r.restored&&!r.stopped&&!r.requesting&&!aiBusy&&!localAiBusy&&r.next<r.titles.length);
        guidancePause.setEnabled(!r.stopped&&!r.paused&&r.next<r.titles.length);
        guidanceStop.setEnabled(!r.stopped&&r.next<r.titles.length);
        guidanceReview.setEnabled(r.next>0);
    }
    private void reviewGuidance(GuidanceRun r){
        if(r.next==0||!validScope()||!guidanceMatches(r))return;
        String[] items=new String[r.next];
        for(int i=0;i<items.length;i++)items[i]=(i+1)+". "+r.titles[i];
        new AlertDialog.Builder(this).setTitle(R.string.guidance_review).setItems(items,(d,i)->{
            String value=t(R.string.guidance_report_notice)+"\n\n"+r.models[i]+" | "+r.language+" | UTC: "+r.dates[i]+"\n"+items[i]+"\n\n"+r.answers[i];
            new AlertDialog.Builder(this).setTitle(R.string.guidance_review).setMessage(value).setNegativeButton(android.R.string.ok,null)
                .setPositiveButton(R.string.share,(x,y)->{
                    Intent share=new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,value);
                    startActivity(Intent.createChooser(share,t(R.string.share)));
                }).show();
        }).setNegativeButton(android.R.string.cancel,null).show();
    }
    private void guidanceStep(GuidanceRun r){
        if(guidance!=r||r.stopped||r.paused||r.requesting||r.saving||r.next>=r.titles.length||!guidanceForeground||!validScope()||!guidanceMatches(r)||
            guidanceDialog==null||!guidanceDialog.isShowing()||aiBusy||localAiBusy){r.paused=true;renderGuidance();return;}
        if(r.chat&&!ai.permitted()||!r.chat&&(!localAiPrefs().getBoolean("attested",false)||!localEndpoint().equals(r.endpoint))){
            r.failed=true;r.paused=true;renderGuidance();return;
        }
        // Cloud guidance requires validated internet. Local servers may remain
        // reachable on a private network without validated internet.
        if(GuidanceConnectivity.blocksRequest(r.chat,!r.chat||feedNetworkAvailable())){
            r.paused=true;renderGuidance();return;
        }
        // Restored titles are untrusted report data, never prompt inputs.
        if(!GuidancePrivacy.permits(r.restored,r.titles,controls,r.language,effectiveLanguage)){
            r.paused=true;renderGuidance();return;
        }
        final int index=r.next, expectedScope=scopeRevision;
        final String chosenId=r.chatModelId,chosenName=r.chatModelName;
        r.requesting=true;if(r.chat)aiBusy=true;else localAiBusy=true;renderGuidance();
        ExecutorService worker=r.chat?aiExecutor:localAiExecutor;
        worker.execute(()->{
            String answer=null,modelId=chosenId,modelName=chosenName;
            try{
                if(r.chat){
                    if(modelId.isEmpty()){
                        java.util.List<ChatGptClient.Model> list=ai.models();ChatGptClient.Model model=null;
                        for(ChatGptClient.Model m:list)if(m.id.equals(r.preference)){model=m;break;}
                        if(model==null&&"auto".equals(r.preference))model=ChatGptClient.latest(list);
                        if(model==null)throw new IllegalStateException("Model");
                        modelId=model.id;modelName=model.name;
                    }
                    answer=ai.suggest(modelId,"Respond in language "+r.language+". Provide generic defensive cybersecurity audit guidance: evidence to collect, verification criteria and remediation recommendations. No company-specific conclusions, invented findings, compliance scores, or claims of verified controls. Control: "+r.titles[index]);
                }else{modelName=r.localModel.name;answer=LocalAi.generate(r.endpoint,r.localModel,r.language,r.titles[index]);}
                if(answer!=null)answer=answer.replaceAll("[\\p{Cc}&&[^\\n\\t]]|[\\u202A-\\u202E\\u2066-\\u2069]","");
                if(answer==null||answer.trim().isEmpty()||answer.length()>24000||modelName==null||modelName.trim().isEmpty()||modelName.length()>250)throw new IllegalStateException("Response limit");
            }catch(Exception e){answer=null;}
            final String result=answer,id=modelId,name=modelName;
            runOnUiThread(()->{
                if(!alive())return;
                if(r.chat)aiBusy=false;else localAiBusy=false;r.requesting=false;
                if(guidance!=r||r.stopped){renderGuidance();return;}
                if(expectedScope!=scopeRevision||!validScope()||!guidanceMatches(r)){r.paused=true;renderGuidance();return;}
                if(result==null){r.failed=true;r.paused=true;renderGuidance();return;}
                if(r.chat){r.chatModelId=id;r.chatModelName=name;}
                boolean fits=false;
                try{
                    fits=GuidanceRows.append(r.answers,r.models,r.dates,r.next,index,result,name,
                        java.time.Instant.now().toString(),count->{
                            try{return guidanceFits(r,count);}catch(org.json.JSONException e){return false;}
                        });
                }catch(RuntimeException ignored){}
                if(!fits){r.limitReached=true;r.stopped=true;r.paused=true;renderGuidance();return;}
                r.next=index+1;r.failed=false;
                if(!r.automatic||r.next==r.titles.length)r.paused=true;
                if(r.checkpoint){checkpointGuidance(r);return;}
                renderGuidance();
                if(r.automatic&&!r.paused)guidanceStep(r);
            });
        });
    }
    private void localAiDraft(){
        if(localAiBusy){info(R.string.local_ai_title,t(R.string.local_ai_busy));return;}
        final String base=localEndpoint();
        final LocalAi.Model model=LocalAi.select(localModels,localPreference());
        if(!localAiPrefs().getBoolean("attested",false)||!catalogEndpoint.equals(base)||model==null){
            info(R.string.local_ai_title,t(R.string.local_ai_unavailable));return;
        }
        new AlertDialog.Builder(this).setTitle(R.string.local_ai_draft).setItems(controls,(d,index)->{
            final String control=controls[index],language=effectiveLanguage;
            new AlertDialog.Builder(this).setTitle(model.name).setMessage(t(R.string.local_ai_consent)+"\n\n"+control)
                .setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.language_apply,(x,y)->{
                    if(localAiBusy||!localAiPrefs().getBoolean("attested",false)||!catalogEndpoint.equals(base)||!localEndpoint().equals(base)||!effectiveLanguage.equals(language))return;
                    localAiBusy=true;
                    Toast.makeText(this,R.string.local_ai_busy,Toast.LENGTH_SHORT).show();
                    localAiExecutor.execute(()->{
                        try{
                            String answer=LocalAi.generate(base,model,language,control);
                            runOnUiThread(()->{if(alive()){localAiBusy=false;info(R.string.local_ai_draft,model.name+"\n\n"+control+"\n\n"+answer);}});
                        }catch(Exception e){runOnUiThread(()->{if(alive()){localAiBusy=false;info(R.string.local_ai_title,t(R.string.local_ai_error));}});}
                    });
                }).show();
        }).setNegativeButton(android.R.string.cancel,null).show();
    }
    private final ExecutorService vaultExecutor=Executors.newSingleThreadExecutor();
    private AuditVault vault;
    private FolderArchive archive;
    private TextView archiveStatus;
    private Button modeButton,automaticButton;
    private String auditName="";
    private static final int PICK_ARCHIVE=413, PICK_RECOVERY=414, CREATE_PORTABLE=415, PICK_PORTABLE=416, PICK_BUNDLE=417;
    private byte[] pendingPortable;
    private int portableRevision;
    private boolean pendingBundle;
    private boolean vaultBusy=false;
    private org.json.JSONObject snapshot()throws Exception{
        org.json.JSONObject root=new org.json.JSONObject().put("schema",1).put("savedUtc",java.time.Instant.now().toString()).put("company",company.getText().toString())
            .put("domain",domain.getText().toString()).put("scope",scope.getText().toString());
        root.put("companySize",CompanyProfile.SIZES[sizeIndex()]).put("companySector",CompanyProfile.SECTORS[sectorIndex()])
            .put("allControls",showEverything.isChecked());
        org.json.JSONArray activities=new org.json.JSONArray();
        for(CompanyProfile.Activity activity:extras)activities.put(activity.name());
        root.put("businessActivities",activities);
        if(reviewBookmark!=null)root.put("reviewBookmark",reviewBookmark.encode());
        org.json.JSONArray controlsJson=new org.json.JSONArray(),assetsJson=new org.json.JSONArray(),recordsJson=new org.json.JSONArray();
        for(int i=0;i<statuses.length;i++)controlsJson.put(new org.json.JSONObject().put("state",statuses[i].getSelectedItemPosition()).put("note",evidence[i].getText().toString()).put("marked",reviewMarks[i].isChecked()));
        for(int i=0;i<assetStates.length;i++)assetsJson.put(new org.json.JSONObject().put("state",assetStates[i].getSelectedItemPosition()).put("note",assetNotes[i].getText().toString()));
        for(Asset a:records)recordsJson.put(new org.json.JSONObject().put("id",a.id).put("company",a.company).put("scope",a.scope).put("name",a.name)
            .put("product",a.product).put("version",a.version).put("owner",a.owner).put("category",a.category).put("criticality",a.criticality)
            .put("osvPackage",a.osvPackage).put("osvEcosystem",a.osvEcosystem).put("nvdCpe",a.nvdCpe)
            .put("networkRole",a.networkRole).put("networkAddresses",a.networkAddresses).put("networkInterface",a.networkInterface)
            .put("networkTransport",a.networkTransport).put("networkObserved",a.networkObserved).put("serviceType",a.serviceType).put("serviceName",a.serviceName)
            .put("identityEvidence",a.identityEvidence).put("identityDate",a.identityDate).put("linkedAsset",a.linkedAsset).put("linkEvidence",a.linkEvidence)
            .put("sbomHash",a.sbomHash).put("sbomIndex",a.sbomIndex).put("sbomImported",a.sbomImported));
        root.put("controls",controlsJson).put("categories",assetsJson).put("records",recordsJson);
        if(imported!=null){
            org.json.JSONArray rows=new org.json.JSONArray();
            for(EvidenceImport.Finding f:imported.findings)rows.put(new org.json.JSONObject().put("asset",f.asset).put("title",f.title)
                .put("sourceSeverity",f.sourceSeverity).put("reference",f.reference).put("severity",f.severity).put("review",f.review).put("remediation",f.remediation)
                .put("assetId",f.assetId).put("action",f.action).put("responsible",f.responsible).put("due",f.due).put("retest",f.retest));
            root.put("batch",new org.json.JSONObject().put("company",importedCompany).put("scope",importedScope).put("format",imported.format)
                .put("source",imported.source).put("sha256",imported.sha256).put("rows",rows));
        }
        if(guidance!=null&&guidance.next>0){
            if(!guidanceMatches(guidance)||!guidanceFits(guidance))throw new java.io.IOException("Guidance scope or size");
            root.put("guidance",encodeGuidance(guidance));
        }
        if(historyMatchesCurrent())root.put("historicalRun",historicalRun);
        // Never persist authorization flags, AI credentials or stale HTTPS observations.
        return root;
    }
    private int bounded(org.json.JSONObject o,String key,int count)throws Exception{
        int v=o.getInt(key);if(v<0||v>=count)throw new java.io.IOException("Range");return v;
    }
    private Worksheet decode(String json)throws Exception{
        org.json.JSONObject root=SourcePayload.parseObject(json,AuditVault.MAX);
        if(root.getInt("schema")!=1)throw new java.io.IOException("Schema");
        Worksheet w=new Worksheet();
        w.size=CompanyProfile.index(CompanyProfile.SIZES,root.optString("companySize",""));
        w.sector=CompanyProfile.index(CompanyProfile.SECTORS,root.optString("companySector",""));
        w.full=root.optBoolean("allControls",false);
        w.bookmark=ReviewBookmark.read(root.optJSONObject("reviewBookmark"),statuses.length);
        org.json.JSONArray activities=root.optJSONArray("businessActivities");
        if(activities!=null)for(int i=0;i<activities.length();i++){
            try{w.activities.add(CompanyProfile.Activity.valueOf(activities.optString(i,"")));}
            catch(IllegalArgumentException unknown){w.full=true;}
        }
        w.savedUtc=root.optString("savedUtc","");w.company=root.getString("company");w.domain=root.getString("domain");w.scope=root.getString("scope");w.auditName=root.optString("auditName",w.company);
        w.language=effectiveLanguage;w.observation="";w.needsRecheck=true;w.importedCompany="";w.importedScope="";
        org.json.JSONArray c=root.getJSONArray("controls"),a=root.getJSONArray("categories"),r=root.getJSONArray("records");
        if(c.length()!=statuses.length||a.length()!=assetStates.length||r.length()>100)throw new java.io.IOException("Shape");
        w.states=new int[c.length()];w.notes=new String[c.length()];w.assetStates=new int[a.length()];w.assetNotes=new String[a.length()];
        for(int i=0;i<c.length();i++){org.json.JSONObject row=c.getJSONObject(i);w.states[i]=bounded(row,"state",stateLabels.length);w.notes[i]=row.getString("note");w.marked.set(i,row.optBoolean("marked",false));}
        for(int i=0;i<a.length();i++){org.json.JSONObject row=a.getJSONObject(i);w.assetStates[i]=bounded(row,"state",assetStateLabels.length);w.assetNotes[i]=row.getString("note");}
        w.records=new java.util.ArrayList<>();java.util.HashSet<String> ids=new java.util.HashSet<>();
        for(int i=0;i<r.length();i++){
            org.json.JSONObject row=r.getJSONObject(i);String id=row.getString("id");if(!ids.add(id)||!java.util.UUID.fromString(id).toString().equals(id))throw new java.io.IOException("ID");
            Asset v=new Asset(row.getString("company"),row.getString("scope"),id);
            v.name=row.getString("name");v.product=row.getString("product");v.version=row.getString("version");v.owner=row.getString("owner");
            v.category=bounded(row,"category",assetCategories.length);v.criticality=bounded(row,"criticality",criticalities.length);
            v.identityEvidence=row.optString("identityEvidence","");v.identityDate=row.optString("identityDate","");
            v.linkedAsset=row.optString("linkedAsset","");v.linkEvidence=row.optString("linkEvidence","");
            if(v.identityEvidence.length()>500||v.identityDate.length()>64||v.linkedAsset.length()>36||v.linkEvidence.length()>500)throw new java.io.IOException("Identity");
            v.serviceType=row.optString("serviceType","");v.serviceName=row.optString("serviceName","");
            v.networkRole=row.optString("networkRole","");v.networkAddresses=row.optString("networkAddresses","");
            v.networkInterface=row.optString("networkInterface","");v.networkTransport=row.optString("networkTransport","");v.networkObserved=row.optString("networkObserved","");
            if(!v.networkRole.isEmpty()&&(!java.util.Arrays.asList("local","gateway","service").contains(v.networkRole)||v.networkAddresses.length()>2048||!v.networkInterface.matches("[A-Za-z0-9_.-]{1,64}")||!java.util.Arrays.asList("Wi-Fi","Ethernet").contains(v.networkTransport)||v.networkObserved.length()>64))throw new java.io.IOException("Network observation");
            if("service".equals(v.networkRole)&&(!java.util.Arrays.asList(ServiceDiscovery.TYPES).contains(v.serviceType)||v.serviceName.isEmpty()||v.serviceName.length()>128))throw new java.io.IOException("Service observation");
            v.sbomHash=row.optString("sbomHash","");v.sbomIndex=row.optInt("sbomIndex",-1);v.sbomImported=row.optString("sbomImported","");
            if(!v.sbomHash.isEmpty()){if(!v.sbomHash.matches("[a-f0-9]{64}")||v.sbomIndex<0||v.sbomIndex>=SbomImport.MAX_COMPONENTS||v.sbomImported.length()>64)throw new java.io.IOException("SBOM provenance");java.time.Instant.parse(v.sbomImported);}
            else if(v.sbomIndex!=-1||!v.sbomImported.isEmpty())throw new java.io.IOException("SBOM provenance");
            v.nvdCpe=row.optString("nvdCpe","");if(!NvdClient.valid(v.nvdCpe,v.version))v.nvdCpe="";
            v.osvPackage=row.optString("osvPackage","");v.osvEcosystem=row.has("osvEcosystem")?bounded(row,"osvEcosystem",OsvClient.ECOSYSTEMS.length):0;w.records.add(v);
        }
        for(Asset observationRecord:w.records){
            if(!observationRecord.linkedAsset.isEmpty()){
                boolean ok=false;for(Asset b:w.records)if(b.id.equals(observationRecord.linkedAsset)&&verifiedIdentity(b)&&observationRecord.company.equals(b.company)&&observationRecord.scope.equals(b.scope))ok=true;
                if(!ok||observationRecord.networkRole.isEmpty()||observationRecord.linkEvidence.trim().isEmpty())throw new java.io.IOException("Identity link");
            }
        }
        if(root.has("batch")){
            org.json.JSONObject b=root.getJSONObject("batch");org.json.JSONArray rows=b.getJSONArray("rows");
            if(rows.length()>EvidenceImport.MAX_FINDINGS||!b.getString("sha256").matches("[0-9a-f]{64}"))throw new java.io.IOException("Batch");
            java.util.List<EvidenceImport.Finding> list=new java.util.ArrayList<>();
            for(int i=0;i<rows.length();i++){
                org.json.JSONObject f=rows.getJSONObject(i);
                EvidenceImport.Finding v=new EvidenceImport.Finding(f.getString("asset"),f.getString("title"),f.getString("sourceSeverity"),f.getString("reference"),bounded(f,"severity",severityLabels.length));
                v.review=bounded(f,"review",reviewLabels.length);v.remediation=bounded(f,"remediation",remediationStates.length);
                v.assetId=f.getString("assetId");if(!v.assetId.isEmpty()&&!ids.contains(v.assetId))throw new java.io.IOException("Link");
                v.action=f.getString("action");v.responsible=f.getString("responsible");v.due=f.getString("due");v.retest=f.getString("retest");list.add(v);
            }
            w.imported=new EvidenceImport.Batch(b.getString("format"),b.getString("sha256"),b.getString("source"),list);
            w.importedCompany=b.getString("company");w.importedScope=b.getString("scope");
        }
        if(root.has("guidance"))w.savedGuidance=decodeGuidance(root.getJSONObject("guidance"),w.company,w.scope,w.domain);
        if(root.has("historicalRun"))w.history=validateHistory(root.getJSONObject("historicalRun"),w.company,w.scope,w.domain);
        return w;
    }
    private boolean worksheetBusy(){
        return autoAuditActive!=null||vaultBusy||importing||!check.isEnabled()||osvBusy||nvdBusy||pdfBusy||pendingPdf!=null||pendingPortable!=null||serviceDiscovery!=null||aiBusy||localAiBusy;
    }
    private boolean cleanScope(){
        String c=company.getText().toString(),s=scope.getText().toString();
        if(c.trim().isEmpty()||s.trim().isEmpty())return false;
        if(guidance!=null&&guidance.next>0&&!guidanceMatches(guidance))return false;
        for(Asset a:records)if(!c.equals(a.company)||!s.equals(a.scope))return false;
        return imported==null||(c.equals(importedCompany)&&s.equals(importedScope));
    }
    // A weak reference lets in-process instrumentation interact with the real
    // worksheet controls without inspecting other windows or retaining forms.
    private java.lang.ref.WeakReference<AlertDialog> worksheetDialog=new java.lang.ref.WeakReference<>(null);
    AlertDialog currentWorksheetDialog(){return worksheetDialog.get();}
    private void showWorksheetDialog(AlertDialog dialog){
        worksheetDialog=new java.lang.ref.WeakReference<>(dialog);
        dialog.show();
    }
    private void newAudit(){
        if(worksheetBusy()){info(R.string.vault_title,t(R.string.vault_busy));return;}
        showWorksheetDialog(new AlertDialog.Builder(this).setTitle(R.string.audit_new).setMessage(R.string.audit_new_confirm)
            .setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.audit_new,(d,w)->{
                if(worksheetBusy())return;
                Worksheet empty=new Worksheet();empty.company="";empty.domain="";empty.scope="";empty.language=effectiveLanguage;empty.observation="";
                empty.importedCompany="";empty.importedScope="";empty.records=new java.util.ArrayList<>();
                empty.states=new int[statuses.length];empty.notes=new String[statuses.length];java.util.Arrays.fill(empty.notes,"");
                empty.assetStates=new int[assetStates.length];empty.assetNotes=new String[assetStates.length];java.util.Arrays.fill(empty.assetNotes,"");
                applyWorksheet(empty);updateSummary();pageRoot.requestFocus();
            }).create());
    }
    private boolean automaticMode(){return getSharedPreferences("settings",MODE_PRIVATE).getBoolean("automatic_mode",false);}
    private void updateMode(){
        if(modeButton!=null)modeButton.setText(t(R.string.audit_mode)+": "+t(automaticMode()?R.string.guidance_auto:R.string.guidance_manual));
        if(automaticButton!=null)automaticButton.setVisibility(automaticMode()?View.VISIBLE:View.GONE);
    }
    private void chooseMode(){
        if(worksheetBusy()){info(R.string.vault_title,t(R.string.vault_busy));return;}
        showWorksheetDialog(new AlertDialog.Builder(this).setTitle(R.string.audit_mode)
            .setSingleChoiceItems(new String[]{t(R.string.guidance_auto),t(R.string.guidance_manual)},automaticMode()?0:1,(d,i)->{
                getSharedPreferences("settings",MODE_PRIVATE).edit().putBoolean("automatic_mode",i==0).apply();
                updateMode();archiveConfiguration(false);d.dismiss();
            }).setNegativeButton(android.R.string.cancel,null).create());
    }
    private String folderDisplay(){return archive.selected()==null?t(R.string.archive_internal):archive.label();}
    private void refreshArchiveStatus(){if(archiveStatus!=null)archiveStatus.setText(t(R.string.archive_location)+":\n"+folderDisplay());}
    private String configJson()throws Exception{
        return new org.json.JSONObject().put("schema",1).put("language",preference(this)).put("automaticMode",automaticMode())
            .put("chatModel",modelPreference()).put("localModel",localPreference()).put("localEndpoint",localEndpoint())
            .put("localAuthorized",localAiPrefs().getBoolean("attested",false)).toString();
    }
    private void archiveConfiguration(boolean notify){
        final Uri tree=archive.selected();if(tree==null)return;
        final String json;try{json=configJson();}catch(Exception e){return;}
        vaultExecutor.execute(()->{
            boolean ok=false;try{archive.saveConfig(tree,json);ok=true;}catch(Exception ignored){}
            final boolean saved=ok;
            if(notify||!saved)runOnUiThread(()->{if(alive())info(R.string.archive_title,t(saved?R.string.vault_done:R.string.archive_error)+"\n\n"+folderDisplay());});
        });
    }
    private void chooseArchiveFolder(){
        if(worksheetBusy()){info(R.string.vault_title,t(R.string.vault_busy));return;}
        new AlertDialog.Builder(this).setTitle(R.string.archive_title).setMessage(t(R.string.archive_notice)+"\n\n"+folderDisplay())
            .setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.archive_choose,(d,w)->{
                try{Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
                    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
                    startActivityForResult(intent,PICK_ARCHIVE);
                }catch(Exception e){info(R.string.archive_title,t(R.string.archive_error));}
            }).show();
    }
    private void receiveArchiveFolder(int resultCode,Intent data){
        if(resultCode!=RESULT_OK||data==null||data.getData()==null||worksheetBusy())return;
        try{
            Uri tree=data.getData();int flags=data.getFlags()&(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            if(flags!=(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION))throw new java.io.IOException("Permission");
            getContentResolver().takePersistableUriPermission(tree,Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);archive.select(tree);refreshArchiveStatus();archiveConfiguration(true);
        }catch(Exception e){info(R.string.archive_title,t(R.string.archive_error));}
    }
    private void chooseRecovery(){
        if(worksheetBusy()){info(R.string.vault_title,t(R.string.vault_busy));return;}
        new AlertDialog.Builder(this).setTitle(R.string.recovery_title).setMessage(R.string.recovery_notice)
            .setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.recovery_choose,(d,w)->{
                if(worksheetBusy())return;
                try{
                    Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    startActivityForResult(intent,PICK_RECOVERY);
                }catch(Exception e){info(R.string.recovery_title,t(R.string.recovery_error));}
            }).show();
    }
    private void receiveRecovery(int resultCode,Intent data){
        if(resultCode!=RESULT_OK||data==null||data.getData()==null||worksheetBusy())return;
        final Uri uri=data.getData();final int fg=collectorForegroundRevision,rev=scopeRevision;
        if(!"content".equals(uri.getScheme())){info(R.string.recovery_title,t(R.string.recovery_error));return;}
        vaultBusy=true;
        AlertDialog waiting=new AlertDialog.Builder(this).setTitle(R.string.recovery_title).setMessage(R.string.vault_busy).setCancelable(false).create();waiting.show();
        vaultExecutor.execute(()->{
            String json=null;
            try(java.io.InputStream in=getContentResolver().openInputStream(uri)){
                json=vault.recoverArchive(AuditArchiveFormat.read(in));
            }catch(Exception ignored){}
            final String loaded=json;
            runOnUiThread(()->{
                if(!alive())return;waiting.dismiss();vaultBusy=false;
                if(fg!=collectorForegroundRevision||rev!=scopeRevision||!guidanceForeground)return;
                previewRecovered(loaded,rev,fg);
            });
        });
    }
    private void previewRecovered(String loaded,int rev,int fg){
                try{
                    if(loaded==null)throw new java.io.IOException("Read");
                    Worksheet restored=decode(loaded);
                    if(restored.company.trim().isEmpty()||restored.scope.trim().isEmpty())throw new java.io.IOException("Scope");
                    for(Asset a:restored.records)if(!restored.company.equals(a.company)||!restored.scope.equals(a.scope))throw new java.io.IOException("Scope");
                    if(restored.imported!=null&&(!restored.company.equals(restored.importedCompany)||!restored.scope.equals(restored.importedScope)))throw new java.io.IOException("Scope");
                    org.json.JSONObject root=new org.json.JSONObject(loaded);
                    String date=root.optString("savedUtc","");
                    String detail=t(R.string.recovery_confirm)+"\n\n"+t(R.string.audit_name)+": "+restored.auditName+"\n"+
                        t(R.string.company)+": "+restored.company+"\n"+t(R.string.enterprise_scope)+": "+restored.scope+"\n"+
                        t(R.string.domain)+": "+restored.domain+"\nUTC: "+date;
                    TextView message=new TextView(this);message.setText(detail);message.setTextIsSelectable(true);infoPanel(message);
                    ScrollView scroll=new ScrollView(this);scroll.addView(message);
                    new AlertDialog.Builder(this).setTitle(R.string.recovery_title).setView(scroll).setNegativeButton(android.R.string.cancel,null)
                        .setPositiveButton(R.string.audit_save_new,(d,w)->{
                            if(!alive()||worksheetBusy()||fg!=collectorForegroundRevision||rev!=scopeRevision||!guidanceForeground)return;
                            saveRecovered(loaded,fg);
                        }).show();
                }catch(Exception e){info(R.string.recovery_title,t(R.string.recovery_error));}

    }
    private void saveRecovered(String json,int fg){
        vaultBusy=true;
        AlertDialog waiting=new AlertDialog.Builder(this).setTitle(R.string.recovery_title).setMessage(R.string.vault_busy).setCancelable(false).create();waiting.show();
        vaultExecutor.execute(()->{
            boolean ok=false,full=false;
            try{
                if(vault.list().size()>=AuditVault.MAX_SLOTS)full=true;
                else{vault.saveNew(json);ok=true;}
            }catch(Exception ignored){}
            final boolean saved=ok,limit=full;
            runOnUiThread(()->{
                if(!alive())return;waiting.dismiss();vaultBusy=false;
                if(fg!=collectorForegroundRevision||!guidanceForeground)return;
                info(R.string.recovery_title,t(saved?R.string.recovery_done:limit?R.string.audit_limit:R.string.recovery_error));
            });
        });
    }
    private void portablePassword(boolean export,java.util.function.Consumer<char[]> action){portablePassword(export,false,action);}
    private void portablePassword(boolean export,boolean bundle,java.util.function.Consumer<char[]> action){
        final int rev=scopeRevision,fg=collectorForegroundRevision;
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(18),dp(10),dp(18),dp(10));
        TextView notice=new TextView(this);notice.setText(bundle?(export?R.string.bundle_notice:R.string.bundle_restore_notice):(export?R.string.portable_notice:R.string.portable_import_notice));panel.addView(notice);
        EditText first=pairingField(panel,R.string.portable_password,PortableAudit.MAX_PASSWORD,true);
        EditText second=export?pairingField(panel,R.string.portable_repeat,PortableAudit.MAX_PASSWORD,true):null;
        ScrollView scroll=new ScrollView(this);scroll.addView(panel);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(bundle?(export?R.string.bundle_export:R.string.bundle_import):(export?R.string.portable_export:R.string.portable_import)).setView(scroll)
            .setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.language_apply,null).create();
        dialog.setOnDismissListener(d->{first.setText("");if(second!=null)second.setText("");});
        dialog.show();
        dialog.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            if(!alive()||worksheetBusy()||rev!=scopeRevision||fg!=collectorForegroundRevision||!guidanceForeground){dialog.dismiss();return;}
            char[] pass=new char[first.length()];first.getText().getChars(0,first.length(),pass,0);
            if(pass.length<PortableAudit.MIN_PASSWORD){java.util.Arrays.fill(pass,'\0');first.setError(t(R.string.portable_password_error));return;}
            if(second!=null){
                char[] again=new char[second.length()];second.getText().getChars(0,second.length(),again,0);
                boolean match=java.util.Arrays.equals(pass,again);java.util.Arrays.fill(again,'\0');
                if(!match){java.util.Arrays.fill(pass,'\0');second.setError(t(R.string.portable_password_error));return;}
            }
            first.setText("");if(second!=null)second.setText("");dialog.dismiss();action.accept(pass);
        });
    }
    private void exportPortable(){
        if(worksheetBusy()){info(R.string.vault_title,t(R.string.vault_busy));return;}
        if(!cleanScope()){info(R.string.vault_title,t(R.string.audit_scope_error));return;}
        portablePassword(true,pass->{
            final String json;
            try{json=snapshot().put("auditName",auditName.isEmpty()?company.getText().toString():auditName).toString();}
            catch(Exception e){java.util.Arrays.fill(pass,'\0');info(R.string.portable_export,t(R.string.portable_error));return;}
            final int rev=scopeRevision,fg=collectorForegroundRevision;
            vaultBusy=true;
            AlertDialog waiting=new AlertDialog.Builder(this).setTitle(R.string.portable_export).setMessage(R.string.vault_busy).setCancelable(false).create();waiting.show();
            vaultExecutor.execute(()->{
                byte[] result=null;try{result=PortableAudit.encrypt(json,pass);}catch(Exception ignored){}finally{java.util.Arrays.fill(pass,'\0');}
                final byte[] encrypted=result;
                runOnUiThread(()->{
                    if(!alive())return;waiting.dismiss();vaultBusy=false;
                    if(rev!=scopeRevision||fg!=collectorForegroundRevision||!guidanceForeground)return;
                    if(encrypted==null){info(R.string.portable_export,t(R.string.portable_error));return;}
                    try{
                        pendingPortable=encrypted;portableRevision=rev;pendingBundle=false;
                        Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/octet-stream")
                            .putExtra(Intent.EXTRA_TITLE,"ITSECQ-"+java.util.UUID.randomUUID()+".itsecq")
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                        startActivityForResult(intent,CREATE_PORTABLE);
                    }catch(Exception e){pendingPortable=null;info(R.string.portable_export,t(R.string.portable_error));}
                });
            });
        });
    }
    private void portableDestination(int resultCode,Intent data){
        byte[] encrypted=pendingPortable;pendingPortable=null;
        final boolean bundle=pendingBundle;pendingBundle=false;
        final int title=bundle?R.string.bundle_export:R.string.portable_export;
        if(resultCode!=RESULT_OK)return;
        if(encrypted==null||data==null||data.getData()==null||!"content".equals(data.getData().getScheme())||portableRevision!=scopeRevision){
            info(title,t(R.string.portable_error));return;
        }
        Uri uri=data.getData();vaultBusy=true;
        AlertDialog waiting=new AlertDialog.Builder(this).setTitle(title).setMessage(R.string.vault_busy).setCancelable(false).create();waiting.show();
        vaultExecutor.execute(()->{
            boolean ok=false;
            try{
                VerifiedDocument.write(encrypted,()->getContentResolver().openOutputStream(uri,"wt"),
                        ()->getContentResolver().openInputStream(uri));
                ok=true;
            }catch(Exception ignored){}
            final boolean saved=ok;
            runOnUiThread(()->{if(alive()){waiting.dismiss();vaultBusy=false;info(title,t(saved?R.string.portable_saved:R.string.portable_error));}});
        });
    }
    private void choosePortable(){
        if(worksheetBusy()){info(R.string.vault_title,t(R.string.vault_busy));return;}
        try{
            Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivityForResult(intent,PICK_PORTABLE);
        }catch(Exception e){info(R.string.portable_import,t(R.string.portable_error));}
    }
    private void portableSource(int resultCode,Intent data){
        if(resultCode!=RESULT_OK||data==null||data.getData()==null||worksheetBusy())return;
        final Uri uri=data.getData();
        if(!"content".equals(uri.getScheme())){info(R.string.portable_import,t(R.string.portable_error));return;}
        portablePassword(false,pass->{
            final int rev=scopeRevision,fg=collectorForegroundRevision;
            vaultBusy=true;
            AlertDialog waiting=new AlertDialog.Builder(this).setTitle(R.string.portable_import).setMessage(R.string.vault_busy).setCancelable(false).create();waiting.show();
            vaultExecutor.execute(()->{
                String json=null;
                try(java.io.InputStream in=getContentResolver().openInputStream(uri)){
                    json=PortableAudit.decrypt(AuditArchiveFormat.read(in),pass);
                }catch(Exception ignored){}finally{java.util.Arrays.fill(pass,'\0');}
                final String loaded=json;
                runOnUiThread(()->{
                    if(!alive())return;waiting.dismiss();vaultBusy=false;
                    if(rev!=scopeRevision||fg!=collectorForegroundRevision||!guidanceForeground)return;
                    if(loaded==null){info(R.string.portable_import,t(R.string.portable_error));return;}
                    previewRecovered(loaded,rev,fg);
                });
            });
        });
    }
    private void exportBundle(){
        if(worksheetBusy()){info(R.string.vault_title,t(R.string.vault_busy));return;}
        portablePassword(true,true,pass->{
            final String config;
            try{config=new org.json.JSONObject().put("schema",1).put("language",preference(this)).put("automaticMode",automaticMode())
                .put("chatModel",modelPreference()).put("localModel",localPreference()).toString();}
            catch(Exception e){java.util.Arrays.fill(pass,'\0');info(R.string.bundle_export,t(R.string.portable_error));return;}
            final int rev=scopeRevision,fg=collectorForegroundRevision;
            vaultBusy=true;
            AlertDialog waiting=new AlertDialog.Builder(this).setTitle(R.string.bundle_export).setMessage(R.string.vault_busy).setCancelable(false).create();waiting.show();
            vaultExecutor.execute(()->{
                byte[] result=null,plain=null;
                try{plain=BackupBundle.encode(config,vault.exportAll());result=PortableAudit.encryptPayload(plain,pass,true);}
                catch(Exception ignored){}finally{java.util.Arrays.fill(pass,'\0');if(plain!=null)java.util.Arrays.fill(plain,(byte)0);}
                final byte[] encrypted=result;
                runOnUiThread(()->{
                    if(!alive())return;waiting.dismiss();vaultBusy=false;
                    if(rev!=scopeRevision||fg!=collectorForegroundRevision||!guidanceForeground)return;
                    if(encrypted==null){info(R.string.bundle_export,t(R.string.bundle_error));return;}
                    try{
                        pendingPortable=encrypted;portableRevision=rev;pendingBundle=true;
                        Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/octet-stream")
                            .putExtra(Intent.EXTRA_TITLE,"ITSECQ-BACKUP-"+java.util.UUID.randomUUID()+".itsecqb")
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                        startActivityForResult(intent,CREATE_PORTABLE);
                    }catch(Exception e){pendingPortable=null;pendingBundle=false;info(R.string.bundle_export,t(R.string.bundle_error));}
                });
            });
        });
    }
    private void chooseBundle(){
        if(worksheetBusy()){info(R.string.vault_title,t(R.string.vault_busy));return;}
        try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("*/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),PICK_BUNDLE);}
        catch(Exception e){info(R.string.bundle_import,t(R.string.bundle_error));}
    }
    private void bundleSource(int resultCode,Intent data){
        if(resultCode!=RESULT_OK||data==null||data.getData()==null||worksheetBusy())return;
        final Uri uri=data.getData();
        if(!"content".equals(uri.getScheme())){info(R.string.bundle_import,t(R.string.bundle_error));return;}
        portablePassword(false,true,pass->{
            final int rev=scopeRevision,fg=collectorForegroundRevision;
            vaultBusy=true;
            AlertDialog waiting=new AlertDialog.Builder(this).setTitle(R.string.bundle_import).setMessage(R.string.vault_busy).setCancelable(false).create();waiting.show();
            vaultExecutor.execute(()->{
                BackupBundle result=null;byte[] plain=null;AuditVault.RestorePlan scan=null;
                try(java.io.InputStream in=getContentResolver().openInputStream(uri)){
                    plain=PortableAudit.decryptPayload(BackupBundle.read(in),pass,true);result=BackupBundle.decode(plain);
                    scan=vault.planRestore(result.audits);
                }catch(Exception ignored){}finally{java.util.Arrays.fill(pass,'\0');if(plain!=null)java.util.Arrays.fill(plain,(byte)0);}
                final BackupBundle bundle=result;final AuditVault.RestorePlan plan=scan;
                runOnUiThread(()->{
                    if(!alive())return;waiting.dismiss();vaultBusy=false;
                    if(rev!=scopeRevision||fg!=collectorForegroundRevision||!guidanceForeground)return;
                    if(bundle==null||plan==null||plan.room<0){info(R.string.bundle_import,t(R.string.bundle_error));return;}
                    previewBundle(bundle,rev,fg,plan);
                });
            });
        });
    }
    private void previewBundle(BackupBundle bundle,int rev,int fg,AuditVault.RestorePlan plan){
        try{
            org.json.JSONObject config=new org.json.JSONObject(bundle.config);
            if(config.getInt("schema")!=1)throw new java.io.IOException("Config schema");
            String lang=config.getString("language"),chat=config.getString("chatModel"),local=config.getString("localModel");
            boolean auto=config.getBoolean("automaticMode");
            if((!"auto".equals(lang)&&!supported(lang))||chat.isEmpty()||local.isEmpty()||chat.length()>250||local.length()>250)throw new java.io.IOException("Config");
            java.util.List<String> labels=new java.util.ArrayList<>();
            java.util.List<String> fresh=new java.util.ArrayList<>(),skipped=new java.util.ArrayList<>();
            int position=0;
            for(String json:bundle.audits){
                if(json.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>AuditVault.MAX)throw new java.io.IOException("Size");
                Worksheet old=decode(json);
                if(old.company.trim().isEmpty()||old.scope.trim().isEmpty())throw new java.io.IOException("Scope");
                for(Asset row:old.records)if(!old.company.equals(row.company)||!old.scope.equals(row.scope))throw new java.io.IOException("Scope");
                if(old.imported!=null&&(!old.company.equals(old.importedCompany)||!old.scope.equals(old.importedScope)))throw new java.io.IOException("Scope");
                String label=old.auditName+" | "+old.company+"\n"+old.scope;
                try{
                    java.time.Instant saved=java.time.Instant.parse(old.savedUtc);
                    label+="\n"+java.time.format.DateTimeFormatter.ofLocalizedDateTime(java.time.format.FormatStyle.MEDIUM)
                        .withLocale(getResources().getConfiguration().getLocales().get(0))
                        .withZone(java.time.ZoneId.systemDefault()).format(saved);
                }catch(java.time.DateTimeException ignored){/* Legacy records can lack a date. */}
                if(plan.include[position++]){fresh.add(json);labels.add(label);}
                else skipped.add(label);
            }
            BackupBundle candidates=new BackupBundle(bundle.config,fresh);
            RestorePicker picker=new RestorePicker(this,labels,plan.room,skipped,plan.unreadable);
            AlertDialog dialog=new AlertDialog.Builder(this).setTitle(R.string.bundle_import).setView(picker)
                .setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.language_apply,(d,w)->{
                    if(worksheetBusy()||rev!=scopeRevision||fg!=collectorForegroundRevision||!guidanceForeground||!picker.valid())return;
                    saveBundle(picker.selection(candidates),picker.prefs.isChecked(),lang,auto,chat,local);
                }).create();
            dialog.show();
            picker.bind(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        }catch(Exception e){info(R.string.bundle_import,t(R.string.bundle_error));}
    }
    private void saveBundle(BackupBundle bundle,boolean restorePrefs,String lang,boolean auto,String chat,String local){
        vaultBusy=true;
        AlertDialog waiting=new AlertDialog.Builder(this).setTitle(R.string.bundle_import).setMessage(R.string.vault_busy).setCancelable(false).create();waiting.show();
        vaultExecutor.execute(()->{
            boolean ok=false,settingsOk=true;
            try{
                vault.saveUnique(bundle.audits);ok=true;
                if(restorePrefs){
                    boolean localOk=localAiPrefs().edit().putString("model",local).commit();
                    boolean generalOk=getSharedPreferences("settings",MODE_PRIVATE).edit().putString("language",lang).putBoolean("automatic_mode",auto).putString("ai_model",chat).commit();
                    settingsOk=localOk&&generalOk;
                }
            }catch(Exception e){if(ok)settingsOk=false;}
            final boolean saved=ok,preferencesSaved=settingsOk;
            runOnUiThread(()->{
                if(!alive())return;waiting.dismiss();vaultBusy=false;updateMode();
                int message=!saved?R.string.bundle_error:!preferencesSaved?R.string.bundle_prefs_error:R.string.bundle_done;
                new AlertDialog.Builder(this).setTitle(R.string.bundle_import).setMessage(message).setPositiveButton(android.R.string.ok,(d,w)->{
                    if(saved&&restorePrefs&&alive()){archiveConfiguration(false);recreate();}
                }).show();
            });
        });
    }
    private void startAutomaticWorkflow(){
        if(!automaticMode()||worksheetBusy()||!validScope()||!cleanScope()){info(R.string.auto_title,t(R.string.corr_scope));return;}
        if(publicRefresh.busy()){info(R.string.feed_title,t(R.string.feed_running));return;}
        final int rev=scopeRevision,fg=collectorForegroundRevision;
        final String c=company.getText().toString(),s=scope.getText().toString();
        final boolean[] network={false};
        new AlertDialog.Builder(this).setTitle(R.string.auto_title).setMultiChoiceItems(new String[]{t(R.string.auto_network_opt)},network,(d,i,on)->network[i]=on)
            .setNeutralButton(R.string.help,(d,w)->info(R.string.auto_title,t(R.string.auto_workflow_notice)))
            .setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.auto_start,(d,w)->{
                if(!automaticMode()||rev!=scopeRevision||fg!=collectorForegroundRevision||!sameScope(c,s)||!cleanScope()||worksheetBusy()||!guidanceForeground)return;
                if(network[0]){
                    try{
                        NetworkInventory.Snapshot n=NetworkInventory.read(this);
                        java.util.List<Asset> added=new java.util.ArrayList<>();
                        for(NetworkInventory.Candidate item:n.candidates){
                            boolean duplicate=false;
                            for(Asset a:scopedRecords())if(a.networkRole.equals(item.role)&&a.networkAddresses.equals(item.addresses)&&a.networkInterface.equals(n.iface)&&a.networkTransport.equals(n.transport)){duplicate=true;break;}
                            if(!duplicate){
                                Asset a=new Asset(c,s);a.name="NET-"+java.util.UUID.randomUUID();a.category="local".equals(item.role)?2:0;
                                a.networkRole=item.role;a.networkAddresses=item.addresses;a.networkInterface=n.iface;a.networkTransport=n.transport;a.networkObserved=n.checked;added.add(a);
                            }
                        }
                        if(records.size()+added.size()>100)throw new java.io.IOException("Limit");
                        if(!n.sameConfiguration(NetworkInventory.read(this)))throw new java.io.IOException("Network changed");
                        records.addAll(added);updateRecords();
                    }catch(Exception e){Toast.makeText(this,R.string.net_error,Toast.LENGTH_LONG).show();}
                }
                Runnable next=()->{
                    if(!alive()||!guidanceForeground||fg!=collectorForegroundRevision||rev!=scopeRevision||!sameScope(c,s)||!automaticMode())return;
                    selectAutoAudit();
                };
                if(permission.isChecked())checkDomain(next);else next.run();
            }).show();
    }
    private void compareAdvisories(){
        if(worksheetBusy()){info(R.string.vault_title,t(R.string.vault_busy));return;}
        if(!cleanScope()||!historyMatchesCurrent()){info(R.string.trend_title,t(R.string.history_empty));return;}
        final int rev=scopeRevision,fg=collectorForegroundRevision;
        final String c=company.getText().toString(),sc=scope.getText().toString(),dom=domain.getText().toString();
        final org.json.JSONObject latest=historicalRun;
        vaultBusy=true;
        AlertDialog waiting=new AlertDialog.Builder(this).setTitle(R.string.trend_title).setMessage(R.string.vault_busy).setCancelable(false).create();waiting.show();
        vaultExecutor.execute(()->{
            java.util.List<AuditVault.Slot> candidates=new java.util.ArrayList<>();boolean ok=false;
            try{for(AuditVault.Slot slot:vault.list())if(slot.readable&&slot.company.equals(c)&&slot.scope.equals(sc)&&slot.domain.equals(dom))candidates.add(slot);ok=true;}catch(Exception ignored){}
            final boolean loaded=ok;
            runOnUiThread(()->{
                if(!alive())return;waiting.dismiss();vaultBusy=false;
                if(rev!=scopeRevision||fg!=collectorForegroundRevision||!guidanceForeground||historicalRun!=latest||!historyMatchesCurrent()||!cleanScope())return;
                if(!loaded){info(R.string.trend_title,t(R.string.vault_error));return;}
                if(candidates.isEmpty()){info(R.string.trend_title,t(R.string.delta_empty));return;}
                String[] labels=new String[candidates.size()];for(int i=0;i<labels.length;i++)labels[i]=slotLabel(candidates.get(i));
                new AlertDialog.Builder(this).setTitle(R.string.delta_baseline).setItems(labels,(d,i)->{
                    if(rev==scopeRevision&&fg==collectorForegroundRevision&&guidanceForeground&&historicalRun==latest&&historyMatchesCurrent()&&cleanScope()&&!worksheetBusy())readAdvisoryComparison(candidates.get(i),latest,rev,fg);
                }).setNegativeButton(android.R.string.cancel,null).show();
            });
        });
    }
    private void readAdvisoryComparison(AuditVault.Slot slot,org.json.JSONObject latest,int rev,int fg){
        final String c=company.getText().toString(),sc=scope.getText().toString(),dom=domain.getText().toString();
        vaultBusy=true;
        AlertDialog waiting=new AlertDialog.Builder(this).setTitle(R.string.trend_title).setMessage(R.string.vault_busy).setCancelable(false).create();waiting.show();
        vaultExecutor.execute(()->{
            String json=null;try{json=vault.read(slot);}catch(Exception ignored){}
            final String loaded=json;
            runOnUiThread(()->{
                if(!alive())return;waiting.dismiss();vaultBusy=false;
                if(rev!=scopeRevision||fg!=collectorForegroundRevision||!guidanceForeground||historicalRun!=latest||!historyMatchesCurrent()||!cleanScope())return;
                try{
                    if(loaded==null)throw new java.io.IOException("Read");
                    Worksheet old=decode(loaded);
                    if(!c.equals(old.company)||!sc.equals(old.scope)||!dom.equals(old.domain))throw new java.io.IOException("Scope");
                    if(old.history==null){info(R.string.trend_title,t(R.string.history_empty));return;}
                    if(java.time.Instant.parse(old.history.getString("finished")).isAfter(java.time.Instant.parse(latest.getString("started")))){
                        info(R.string.trend_title,t(R.string.trend_order));return;
                    }
                    showAdvisoryComparison(slot,old,latest,rev,fg);
                }catch(Exception e){info(R.string.trend_title,t(R.string.history_error));}
            });
        });
    }
    private java.util.List<AdvisoryDelta.Group> trendGroups(org.json.JSONObject history)throws Exception{
        java.util.List<AdvisoryDelta.Group> out=new java.util.ArrayList<>();
        org.json.JSONArray rows=history.getJSONArray("rows");
        for(int i=0;i<rows.length();i++){
            org.json.JSONObject row=rows.getJSONObject(i);
            String version=row.getString("version"),eco=row.getString("eco"),pkg=row.getString("package"),cpe=row.getString("cpe");
            for(String source:new String[]{"OSV","NVD"}){
                boolean osv="OSV".equals(source);
                String identity=osv?(OsvClient.valid(eco,pkg,version)?eco+"|"+pkg:""):(NvdClient.valid(cpe,version)?AdvisoryDelta.nvdIdentity(cpe,version):"");
                if(identity.isEmpty())continue;
                java.util.Map<String,String> entries=new java.util.TreeMap<>();org.json.JSONArray adv=row.getJSONArray("advisories");
                for(int j=0;j<adv.length();j++){
                    org.json.JSONObject entry=adv.getJSONObject(j);
                    if(source.equals(entry.getString("source"))&&entries.put(entry.getString("id"),entry.getString("cvss"))!=null)throw new java.io.IOException("Duplicate advisory");
                }
                boolean full=historyClockConsistent(history)&&SourceQuality.comparable(history.optInt("qualityVersion",0),history.getBoolean("stopped"),history.getBoolean("truncated"),
                    row.getInt(osv?"osvState":"nvdState"),row.getInt(osv?"osvCount":"nvdCount"),entries.size(),
                    HistoryPolicy.timestamp(row.getString(osv?"osvChecked":"nvdChecked")));
                out.add(new AdvisoryDelta.Group(row.getString("id"),row.getString("name"),row.getString("product"),version,source,identity,full,entries));
            }
        }
        return out;
    }
    private java.util.Map<String,org.json.JSONObject> trendScores(org.json.JSONObject history)throws Exception{
        java.util.Map<String,org.json.JSONObject> out=new java.util.HashMap<>();
        org.json.JSONArray rows=history.getJSONArray("rows");
        for(int i=0;i<rows.length();i++){
            org.json.JSONObject row=rows.getJSONObject(i);org.json.JSONArray scores=row.getJSONArray("scores");
            for(int j=0;j<scores.length();j++){
                org.json.JSONObject score=scores.getJSONObject(j);
                if(out.put(row.getString("id")+"|"+score.getString("id"),score)!=null)throw new java.io.IOException("Duplicate score");
            }
        }
        return out;
    }
    private java.util.Set<String> trendCves(org.json.JSONObject history,AdvisoryDelta.Group group,String advisory)throws Exception{
        java.util.Set<String> out=new java.util.TreeSet<>();
        if(HistoryPolicy.cve(advisory))out.add(advisory);
        org.json.JSONArray rows=history.getJSONArray("rows");
        for(int i=0;i<rows.length();i++){
            org.json.JSONObject row=rows.getJSONObject(i);if(!group.asset.equals(row.getString("id")))continue;
            org.json.JSONArray adv=row.getJSONArray("advisories");
            for(int j=0;j<adv.length();j++){
                org.json.JSONObject entry=adv.getJSONObject(j);
                if(group.source.equals(entry.getString("source"))&&advisory.equals(entry.getString("id")))
                    for(String alias:entry.getString("aliases").split(",\\s*"))if(HistoryPolicy.cve(alias))out.add(alias);
            }
        }
        return out;
    }
    private int trendLabel(AdvisoryDelta.Status status){
        switch(status){
            case NEW:return R.string.trend_new;
            case PERSISTENT:return R.string.trend_persistent;
            case ABSENT:return R.string.trend_absent;
            case UNCERTAIN_BEFORE:return R.string.trend_uncertain_before;
            default:return R.string.trend_uncertain_after;
        }
    }
    private String trendPercent(double value){return String.format(java.util.Locale.ROOT,"%.4f%%",value*100);}
    private void showAdvisoryComparison(AuditVault.Slot slot,Worksheet baseline,org.json.JSONObject latest,int rev,int fg)throws Exception{
        org.json.JSONObject old=baseline.history;
        java.util.List<AdvisoryDelta.Group> before=trendGroups(old),after=trendGroups(latest);
        java.util.List<AdvisoryDelta.Change> changes=AdvisoryDelta.compare(before,after);
        java.util.Map<String,org.json.JSONObject> oldScores=trendScores(old),newScores=trendScores(latest);
        java.util.Set<String> shownScores=new java.util.HashSet<>();
        StringBuilder text=new StringBuilder(t(R.string.trend_notice)).append("\n\n")
            .append(t(R.string.company)).append(": ").append(baseline.company).append("\n")
            .append(t(R.string.enterprise_scope)).append(": ").append(baseline.scope).append("\n")
            .append(t(R.string.domain)).append(": ").append(baseline.domain).append("\n")
            .append(t(R.string.delta_baseline)).append(": ").append(slotLabel(slot)).append("\nUTC: ").append(old.getString("finished")).append(" → ").append(latest.getString("finished")).append("\n")
            .append("EPSS: ").append(old.getString("epssModel")).append(" / ").append(old.getString("epssDate")).append(" → ").append(latest.getString("epssModel")).append(" / ").append(latest.getString("epssDate")).append("\n")
            .append("CISA KEV: ").append(old.getString("kevVersion")).append(" → ").append(latest.getString("kevVersion")).append("\n\n");
        if(old.optInt("qualityVersion",0)!=SourceQuality.VERSION||latest.optInt("qualityVersion",0)!=SourceQuality.VERSION)text.append(t(R.string.quality_legacy)).append("\n");
        if(old.getBoolean("truncated")||latest.getBoolean("truncated"))text.append(t(R.string.history_truncated)).append("\n");
        if(old.getBoolean("stopped")||latest.getBoolean("stopped"))text.append(t(R.string.auto_stopped)).append("\n");
        text.append(t(R.string.trend_coverage)).append(": ").append(before.stream().filter(g->g.complete).count()).append("/").append(before.size()).append(" → ").append(after.stream().filter(g->g.complete).count()).append("/").append(after.size()).append("\n");
        int[] counts=EvolutionMetrics.observations(changes);
        String[] labels=new String[counts.length];
        for(AdvisoryDelta.Status state:AdvisoryDelta.Status.values()){
            labels[state.ordinal()]=t(trendLabel(state));text.append(labels[state.ordinal()]).append(": ").append(counts[state.ordinal()]).append("\n");
        }
        text.append("\n").append(t(R.string.evolution_remediation)).append("\n").append(t(R.string.evolution_note)).append("\n");
        appendEvolutionRetest(text,t(R.string.delta_baseline)+" ("+slot.date+")",
            baseline.imported!=null&&baseline.company.equals(baseline.importedCompany)&&baseline.scope.equals(baseline.importedScope)?baseline.imported:null);
        appendEvolutionRetest(text,t(R.string.evolution_current)+" (UTC: "+java.time.Instant.now()+")",
            imported!=null&&baseline.company.equals(importedCompany)&&baseline.scope.equals(importedScope)?imported:null);
        text.append("\n").append(t(R.string.nvd_attribution)).append("\n").append(t(R.string.disclaimer)).append("\n");
        for(AdvisoryDelta.Status state:AdvisoryDelta.Status.values()){
            boolean heading=false;
            for(AdvisoryDelta.Change change:changes){
                if(change.status!=state)continue;
                if(!heading){text.append("\n").append(t(trendLabel(state))).append("\n");heading=true;}
                AdvisoryDelta.Group row=change.after!=null?change.after:change.before;
                text.append("\n").append(row.name).append(" | ").append(row.product).append(" | ").append(row.source).append(" | ").append(change.id).append("\n");
                if(change.before!=null&&change.after!=null)text.append(t(R.string.record_version)).append(": ").append(change.before.version).append(" → ").append(change.after.version).append("\n");
                else text.append(t(R.string.record_version)).append(": ").append(row.version).append("\n");
                if(state!=AdvisoryDelta.Status.PERSISTENT)continue;
                String cvss1=change.before.advisories.get(change.id),cvss2=change.after.advisories.get(change.id);
                if(!cvss1.equals(cvss2))text.append("CVSS: ").append(cvss1.isEmpty()?"—":cvss1).append(" → ").append(cvss2.isEmpty()?"—":cvss2).append("\n");
                java.util.Set<String> ids=trendCves(old,change.before,change.id);ids.retainAll(trendCves(latest,change.after,change.id));
                for(String id:ids){
                    String key=row.asset+"|"+id;
                    org.json.JSONObject a=oldScores.get(key),b=newScores.get(key);
                    if(a==null||b==null||!shownScores.add(key))continue;
                    if(a.has("epss")&&b.has("epss")&&Double.compare(a.getDouble("epss"),b.getDouble("epss"))!=0)
                        text.append(id).append(" | EPSS: ").append(trendPercent(a.getDouble("epss"))).append(" → ").append(trendPercent(b.getDouble("epss"))).append("\n");
                    if(a.has("kev")&&b.has("kev")&&a.getBoolean("kev")!=b.getBoolean("kev"))
                        text.append(id).append(" | CISA KEV: ").append(t(a.getBoolean("kev")?R.string.present:R.string.absent)).append(" → ").append(t(b.getBoolean("kev")?R.string.present:R.string.absent)).append("\n");
                }
            }
        }
        final String report=text.toString();
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(18),dp(10),dp(18),dp(10));
        int max=1;for(int n:counts)max=Math.max(max,n);
        for(int i=0;i<counts.length;i++){
            TextView label=new TextView(this);label.setText(labels[i]+": "+counts[i]);bold(label);panel.addView(label);
            ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(max);bar.setProgress(counts[i]);
            bar.setProgressTintList(android.content.res.ColorStateList.valueOf(0xff006891));bar.setContentDescription(labels[i]+": "+counts[i]);
            panel.addView(bar,new LinearLayout.LayoutParams(-1,dp(16)));
        }
        TextView detail=new TextView(this);detail.setText(report);detail.setTextIsSelectable(true);infoPanel(detail);panel.addView(detail);
        ScrollView scroll=new ScrollView(this);scroll.addView(panel);
        new AlertDialog.Builder(this).setTitle(R.string.evolution_title).setView(scroll).setPositiveButton(android.R.string.ok,null)
            .setNeutralButton(R.string.pdf_title,(dialog,which)->{
                if(!trendExportCurrent(latest,rev,fg))return;
                if(!validScope()){info(R.string.pdf_title,t(R.string.import_auth));return;}
                new AlertDialog.Builder(this).setTitle(R.string.pdf_title).setMessage(R.string.pdf_warning).setNegativeButton(android.R.string.cancel,null)
                    .setPositiveButton(R.string.pdf_title,(dd,ww)->{
                        if(trendExportCurrent(latest,rev,fg)&&validScope())renderPdfReport(report,t(R.string.evolution_title),t(R.string.trend_title),labels,counts,"ITSECQ-EVOLUTION");
                    }).show();
            }).show();
    }
    private boolean trendExportCurrent(org.json.JSONObject latest,int rev,int fg){
        return alive()&&!worksheetBusy()&&rev==scopeRevision&&fg==collectorForegroundRevision&&guidanceForeground&&historicalRun==latest&&historyMatchesCurrent()&&cleanScope();
    }
    private void appendEvolutionRetest(StringBuilder text,String heading,EvidenceImport.Batch batch){
        text.append("\n").append(heading).append("\n");
        if(batch==null){text.append(t(R.string.evolution_no_batch)).append("\n");return;}
        EvolutionMetrics.Remediation counts=new EvolutionMetrics.Remediation();
        for(EvidenceImport.Finding f:batch.findings)counts.add(f.review,f.remediation,f.retest);
        text.append("SHA-256: ").append(batch.sha256).append("\n")
            .append(t(R.string.risk_confirmed)).append(" (").append(t(R.string.evolution_confirmed_total)).append("): ").append(counts.confirmed).append("\n")
            .append(t(R.string.evolution_open)).append(": ").append(counts.open).append("\n")
            .append(t(R.string.evolution_closed)).append(": ").append(counts.closedWithRetest).append("\n")
            .append(t(R.string.evolution_unverified)).append(": ").append(counts.closedWithoutRetest).append("\n");
        for(EvidenceImport.Finding f:batch.findings)if(f.review==2&&f.remediation==3&&!f.retest.trim().isEmpty()){
            text.append("\n").append(f.title).append(" | ").append(f.asset).append(" | ").append(f.reference).append("\n")
                .append(t(R.string.fix_retest)).append(": ").append(f.retest).append("\n");
        }
    }
    private void compareInventory(){
        if(worksheetBusy()){info(R.string.vault_title,t(R.string.vault_busy));return;}
        if(!cleanScope()){info(R.string.vault_title,t(R.string.audit_scope_error));return;}
        final int rev=scopeRevision,fg=collectorForegroundRevision;
        final String c=company.getText().toString(),s=scope.getText().toString(),dom=domain.getText().toString();
        vaultBusy=true;
        AlertDialog waiting=new AlertDialog.Builder(this).setTitle(R.string.delta_title).setMessage(R.string.vault_busy).setCancelable(false).create();waiting.show();
        vaultExecutor.execute(()->{
            java.util.List<AuditVault.Slot> candidates=new java.util.ArrayList<>();boolean ok=false;
            try{for(AuditVault.Slot slot:vault.list())if(slot.readable&&slot.company.equals(c)&&slot.scope.equals(s)&&slot.domain.equals(dom))candidates.add(slot);ok=true;}catch(Exception ignored){}
            final boolean loaded=ok;
            runOnUiThread(()->{
                if(!alive())return;waiting.dismiss();vaultBusy=false;
                if(rev!=scopeRevision||fg!=collectorForegroundRevision||!guidanceForeground||!cleanScope())return;
                if(!loaded){info(R.string.delta_title,t(R.string.vault_error));return;}
                if(candidates.isEmpty()){info(R.string.delta_title,t(R.string.delta_empty));return;}
                String[] labels=new String[candidates.size()];for(int i=0;i<labels.length;i++)labels[i]=slotLabel(candidates.get(i));
                new AlertDialog.Builder(this).setTitle(R.string.delta_baseline).setItems(labels,(d,i)->{
                    if(rev==scopeRevision&&fg==collectorForegroundRevision&&guidanceForeground&&cleanScope()&&!worksheetBusy())readComparison(candidates.get(i),rev,fg);
                }).setNegativeButton(android.R.string.cancel,null).show();
            });
        });
    }
    private java.util.List<InventoryDelta.Row> deltaRows(java.util.List<Asset> source,String c,String s){
        java.util.List<InventoryDelta.Row> rows=new java.util.ArrayList<>();
        for(Asset a:source){
            if(!a.company.equals(c)||!a.scope.equals(s))throw new IllegalArgumentException("Scope");
            rows.add(new InventoryDelta.Row(a.id,a.name,a.product,a.version,a.owner,assetCategories[a.category],criticalities[a.criticality]));
        }
        return rows;
    }
    private void readComparison(AuditVault.Slot slot,int rev,int fg){
        final String c=company.getText().toString(),s=scope.getText().toString(),dom=domain.getText().toString();
        final java.util.List<InventoryDelta.Row> current;
        try{current=deltaRows(records,c,s);}catch(Exception e){info(R.string.delta_title,t(R.string.vault_error));return;}
        final String captured=java.time.Instant.now().toString();
        vaultBusy=true;
        AlertDialog waiting=new AlertDialog.Builder(this).setTitle(R.string.delta_title).setMessage(R.string.vault_busy).setCancelable(false).create();waiting.show();
        vaultExecutor.execute(()->{
            String json=null;try{json=vault.read(slot);}catch(Exception ignored){}
            final String loaded=json;
            runOnUiThread(()->{
                if(!alive())return;waiting.dismiss();vaultBusy=false;
                if(rev!=scopeRevision||fg!=collectorForegroundRevision||!guidanceForeground||!cleanScope())return;
                try{
                    if(loaded==null)throw new java.io.IOException("Read");
                    Worksheet old=decode(loaded);
                    if(!c.equals(old.company)||!s.equals(old.scope)||!dom.equals(old.domain))throw new java.io.IOException("Scope");
                    InventoryDelta.Result delta=InventoryDelta.compare(deltaRows(old.records,c,s),current);
                    showComparison(slot,captured,delta);
                }catch(Exception e){info(R.string.delta_title,t(R.string.vault_error));}
            });
        });
    }
    private String deltaRow(InventoryDelta.Row row){
        return row.fields.get(0)+" | "+row.fields.get(1)+" | "+row.fields.get(2)+"\n"+row.id;
    }
    private void showComparison(AuditVault.Slot slot,String captured,InventoryDelta.Result delta){
        StringBuilder text=new StringBuilder(t(R.string.delta_notice)).append("\n\n")
            .append(t(R.string.delta_baseline)).append(": ").append(slotLabel(slot)).append("\nUTC: ").append(captured).append("\n\n");
        text.append(t(R.string.delta_added)).append(": ").append(delta.added.size()).append("\n")
            .append(t(R.string.delta_missing)).append(": ").append(delta.missing.size()).append("\n")
            .append(t(R.string.delta_changed)).append(": ").append(delta.changed.size()).append("\n")
            .append(t(R.string.delta_same)).append(": ").append(delta.unchanged).append("\n");
        if(!delta.added.isEmpty()){text.append("\n").append(t(R.string.delta_added)).append("\n");for(InventoryDelta.Row row:delta.added)text.append("\n").append(deltaRow(row)).append("\n");}
        if(!delta.missing.isEmpty()){text.append("\n").append(t(R.string.delta_missing)).append("\n");for(InventoryDelta.Row row:delta.missing)text.append("\n").append(deltaRow(row)).append("\n");}
        int[] labels={R.string.record_name,R.string.record_product,R.string.record_version,R.string.record_owner,R.string.record_category,R.string.record_criticality};
        if(!delta.changed.isEmpty()){text.append("\n").append(t(R.string.delta_changed)).append("\n");
            for(InventoryDelta.Change change:delta.changed){
                text.append("\n").append(deltaRow(change.after)).append("\n");
                for(int index:change.fields)text.append(t(labels[index])).append(": ").append(change.before.fields.get(index)).append(" → ").append(change.after.fields.get(index)).append("\n");
            }
        }
        TextView detail=new TextView(this);detail.setText(text.toString());detail.setTextIsSelectable(true);infoPanel(detail);
        ScrollView scroll=new ScrollView(this);scroll.addView(detail);
        new AlertDialog.Builder(this).setTitle(R.string.delta_title).setView(scroll).setPositiveButton(android.R.string.ok,null).show();
    }
    private String slotLabel(AuditVault.Slot slot){
        if(!slot.readable)return t(R.string.audit_unreadable)+" · "+slot.id;
        String name=slot.name.trim().isEmpty()?slot.company:slot.name;
        if(name.length()>100)name=name.substring(0,100);
        String scopeLabel=slot.scope.length()>120?slot.scope.substring(0,120):slot.scope;
        String domainLabel=slot.domain.length()>100?slot.domain.substring(0,100):slot.domain;
        return name+"\n"+scopeLabel+(domainLabel.isEmpty()?"":" · "+domainLabel)+"\n"+(slot.date.isEmpty()?slot.id:slot.date+" · "+slot.id.substring(0,Math.min(8,slot.id.length())));
    }
    private void vaultAction(int action){
        if(worksheetBusy()){info(R.string.vault_title,t(R.string.vault_busy));return;}
        if(action==0&&!cleanScope()){info(R.string.vault_title,t(R.string.audit_scope_error));return;}
        vaultBusy=true;
        AlertDialog waiting=new AlertDialog.Builder(this).setTitle(R.string.vault_title).setMessage(R.string.vault_busy).setCancelable(false).create();waiting.show();
        vaultExecutor.execute(()->{
            try{
                java.util.List<AuditVault.Slot> slots=vault.list();
                runOnUiThread(()->{
                    if(!alive())return;waiting.dismiss();vaultBusy=false;
                    showSlots(action,slots);
                });
            }catch(Exception e){runOnUiThread(()->{if(alive()){waiting.dismiss();vaultBusy=false;info(R.string.vault_title,t(R.string.vault_error));}});}
        });
    }
    private void showSlots(int action,java.util.List<AuditVault.Slot> slots){
        if(action!=0&&slots.isEmpty()){info(R.string.vault_title,t(R.string.vault_empty));return;}
        if(action==0){showSaveName(slots);return;}
        java.util.List<AuditVault.Slot> eligible=new java.util.ArrayList<>();
        String c=company.getText().toString(),s=scope.getText().toString(),dom=domain.getText().toString();
        for(AuditVault.Slot slot:slots)if(action!=0||(slot.readable&&slot.company.equals(c)&&slot.scope.equals(s)&&slot.domain.equals(dom)))eligible.add(slot);
        int offset=action==0?1:0;String[] labels=new String[eligible.size()+offset];
        if(action==0)labels[0]=t(R.string.audit_save_new);
        for(int i=0;i<eligible.size();i++)labels[i+offset]=slotLabel(eligible.get(i));
        int title=action==0?R.string.vault_save:action==1?R.string.vault_load:R.string.vault_delete;
        showWorksheetDialog(new AlertDialog.Builder(this).setTitle(title).setItems(labels,(d,i)->{
            AuditVault.Slot slot=action==0&&i==0?null:eligible.get(i-offset);
            if(action==0&&slot==null&&slots.size()>=AuditVault.MAX_SLOTS){info(R.string.vault_title,t(R.string.audit_limit));return;}
            if(action==1&&!slot.readable){info(R.string.vault_title,t(R.string.audit_unreadable));return;}
            confirmSlot(action,slot);
        }).setNegativeButton(android.R.string.cancel,null).create());
    }
    private void showSaveName(java.util.List<AuditVault.Slot> slots){
        final int rev=scopeRevision;
        EditText name=new EditText(this);styleField(name);name.setSingleLine(true);name.setSaveEnabled(false);name.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(120)});
        name.setText(auditName.isEmpty()?company.getText().toString():auditName);
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(18),dp(10),dp(18),dp(10));
        TextView label=new TextView(this);label.setText(R.string.audit_name);panel.addView(label);panel.addView(name);
        TextView location=new TextView(this);location.setText(t(R.string.archive_location)+":\n"+folderDisplay());location.setTextIsSelectable(true);panel.addView(location);
        Button create=aiButton(panel,R.string.audit_save_new,v->{});
        Button replace=aiButton(panel,R.string.audit_replace_named,v->{});
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(R.string.vault_save).setView(panel).setNegativeButton(android.R.string.cancel,null).create();
        create.setOnClickListener(v->{
            String value=name.getText().toString().trim();if(value.isEmpty()){name.setError(t(R.string.audit_name));return;}
            if(rev!=scopeRevision||!cleanScope()||worksheetBusy())return;
            if(slots.size()>=AuditVault.MAX_SLOTS){info(R.string.vault_title,t(R.string.audit_limit));return;}
            dialog.dismiss();performSlot(0,null,value,rev);
        });
        replace.setOnClickListener(v->{
            String value=name.getText().toString().trim();if(value.isEmpty()){name.setError(t(R.string.audit_name));return;}
            if(rev!=scopeRevision||!cleanScope()||worksheetBusy())return;
            java.util.List<AuditVault.Slot> matches=new java.util.ArrayList<>();
            for(AuditVault.Slot slot:slots)if(slot.readable&&slot.name.equals(value)&&slot.company.equals(company.getText().toString())&&slot.scope.equals(scope.getText().toString())&&slot.domain.equals(domain.getText().toString()))matches.add(slot);
            if(matches.isEmpty()){info(R.string.vault_title,t(R.string.audit_no_match));return;}
            dialog.dismiss();String[] labels=new String[matches.size()];for(int i=0;i<labels.length;i++)labels[i]=slotLabel(matches.get(i));
            if(matches.size()==1)confirmSlot(0,matches.get(0),value);
            else new AlertDialog.Builder(this).setTitle(R.string.audit_replace_named).setItems(labels,(d,i)->confirmSlot(0,matches.get(i),value)).setNegativeButton(android.R.string.cancel,null).show();
        });
        showWorksheetDialog(dialog);
    }
    private void confirmSlot(int action,AuditVault.Slot slot){confirmSlot(action,slot,"");}
    private void confirmSlot(int action,AuditVault.Slot slot,String name){
        final int expected=scopeRevision;
        int message=action==0?(slot==null?R.string.audit_save_new:R.string.vault_save_confirm):action==1?R.string.vault_load_confirm:R.string.vault_delete_confirm;
        showWorksheetDialog(new AlertDialog.Builder(this).setTitle(R.string.vault_title).setMessage(t(message)+(slot==null?"":"\n\n"+slotLabel(slot)))
            .setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.language_apply,(d,w)->performSlot(action,slot,name,expected)).create());
    }
    private void performSlot(int action,AuditVault.Slot slot,String name,int expected){
                if(worksheetBusy()||expected!=scopeRevision)return;
                if(action==0&&!cleanScope()){info(R.string.vault_title,t(R.string.audit_scope_error));return;}
                final String data;
                try{data=action==0?snapshot().put("auditName",name).toString():"";}catch(Exception e){info(R.string.vault_title,t(R.string.vault_error));return;}
                final Uri targetFolder=archive.selected();final String savedFolder=folderDisplay();
                vaultBusy=true;
                AlertDialog waiting=new AlertDialog.Builder(this).setTitle(R.string.vault_title).setMessage(R.string.vault_busy).setCancelable(false).create();waiting.show();
                vaultExecutor.execute(()->{
                    String loaded=null;boolean success=false,external=true;
                    try{if(action==0){String id;if(slot==null)id=vault.saveNew(data);else{vault.replace(slot,data);id=slot.id;}success=true;
                            if(targetFolder!=null)try{archive.saveAudit(targetFolder,id,vault.encryptedCopy(id));}catch(Exception e){external=false;}}
                        else if(action==1){loaded=vault.read(slot);success=true;}else{vault.remove(slot);success=true;}}catch(Exception ignored){}
                    final boolean ok=success,archived=external;final String resultJson=loaded;
                    runOnUiThread(()->{
                        if(!alive())return;waiting.dismiss();vaultBusy=false;
                        if(!ok){info(R.string.vault_title,t(R.string.vault_error));return;}
                        if(action==1){
                            try{Worksheet restored=decode(resultJson);applyWorksheet(restored);updateSummary();}
                            catch(Exception e){info(R.string.vault_title,t(R.string.vault_error));return;}
                        }
                        if(action==0){auditName=name;refreshArchiveStatus();info(R.string.vault_title,t(archived?R.string.vault_done:R.string.archive_error)+"\n\n"+t(R.string.archive_location)+":\n"+(archived?savedFolder:t(R.string.archive_internal)));}
                        else info(R.string.vault_title,t(R.string.vault_done));
                    });
                });
    }
    private ChatGptClient ai;
    private final ExecutorService aiExecutor=Executors.newSingleThreadExecutor();
    private boolean aiBusy=false;
    private java.util.List<ChatGptClient.Model> aiModels=new java.util.ArrayList<>();
    private AlertDialog aiDialog;
    private TextView aiStatus;
    private Spinner aiModel;
    private Button aiLoginButton, aiRefreshButton, aiLogoutButton;
    private boolean updatingModel;
    private String modelPreference(){return getSharedPreferences("settings",MODE_PRIVATE).getString("ai_model","auto");}
    private Button aiButton(LinearLayout panel,int label,View.OnClickListener action){
        Button b=new Button(this);b.setAllCaps(false);b.setText(label);styleButton(b,label);b.setOnClickListener(action);panel.addView(b,verticalParams(4,4));return b;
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
                    getSharedPreferences("settings",MODE_PRIVATE).edit().putString("ai_model",pos==0?"auto":aiModels.get(pos-1).id).apply();archiveConfiguration(false);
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
        new AlertDialog.Builder(this).setTitle(R.string.ai_login).setMessage(R.string.ai_plan).setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.ai_login,(d,w)->startChatGptLogin()).show();
    }
    private void startChatGptLogin(){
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
                else if(ai.permitted()){returnAfterLogin();loadModels(false);}
                else info(R.string.ai_settings,t(R.string.ai_no_permission));
            });
        });
    }
    private void returnAfterLogin(){
        // Android may reject background activity starts. A browser link remains available.
        if(!alive()||guidanceForeground)return;
        try{
            startActivity(new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP));
        }catch(RuntimeException ignored){}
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
                    if(model==null&&"auto".equals(pref))model=ChatGptClient.latest(list);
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
    private boolean alive(){return !isFinishing()&&!isDestroyed();}
    private void info(int title,String message){if(alive())showWorksheetDialog(new AlertDialog.Builder(this).setTitle(title).setMessage(message).setPositiveButton(android.R.string.ok,null).create());}
    private void settings(){
        final String current=preference(this);
        String[] labels=LANGUAGE_NAMES.clone();labels[0]=t(R.string.language_auto);
        int selected=0;for(int i=0;i<LANGUAGE_CODES.length;i++)if(LANGUAGE_CODES[i].equals(current))selected=i;
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(18),dp(10),dp(18),dp(10));
        Spinner language=formSpinner(panel,R.string.language_settings,labels,selected);
        Button folder=aiButton(panel,R.string.archive_title,v->{});
        TextView location=new TextView(this);location.setText(folderDisplay());location.setTextIsSelectable(true);panel.addView(location);
        Button local=new Button(this);local.setAllCaps(false);local.setText(R.string.local_ai_title);styleButton(local,R.string.local_ai_title);panel.addView(local,verticalParams(4,4));
        Button chat=new Button(this);chat.setAllCaps(false);chat.setText(R.string.ai_settings);styleButton(chat,R.string.ai_settings);panel.addView(chat,verticalParams(4,4));
        Button manual=new Button(this);manual.setAllCaps(false);manual.setText(R.string.manual_title);styleButton(manual,R.string.manual_title);panel.addView(manual,verticalParams(4,4));
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(R.string.settings).setView(panel).setNegativeButton(android.R.string.cancel,null)
            .setPositiveButton(R.string.language_apply,(d,w)->{
                String next=LANGUAGE_CODES[language.getSelectedItemPosition()];
                if(!next.equals(current)){
                    getSharedPreferences("settings",MODE_PRIVATE).edit().putString("language",next).apply();archiveConfiguration(false);recreate();
                }
            }).create();
        folder.setOnClickListener(v->{dialog.dismiss();chooseArchiveFolder();});
        local.setOnClickListener(v->{dialog.dismiss();localAiSettings();});
        chat.setOnClickListener(v->{dialog.dismiss();aiSettings();});
        manual.setOnClickListener(v->{dialog.dismiss();showManual();});dialog.show();
    }
    private void showManual(){info(R.string.manual_title,t(R.string.help_pending));}
    private static final String[] LANGUAGE_CODES = {"auto","en","ca","es","fr","de","pt","it","zh","hi","ar"};
    private static final String[] LANGUAGE_NAMES = {"", "English","Català","Español","Français","Deutsch","Português","Italiano","简体中文","हिन्दी","العربية"};
    private String effectiveLanguage = "en";
    private static final class Worksheet {
        String company, domain, language, observation;
        int size,sector;boolean full;
        EnumSet<CompanyProfile.Activity> activities=EnumSet.noneOf(CompanyProfile.Activity.class);
        String auditName="",savedUtc="";
        String[] notes, assetNotes;
        final java.util.BitSet marked=new java.util.BitSet();
        ReviewBookmark bookmark;
        int[] states, assetStates;
        String scope;
        EvidenceImport.Batch imported;
        String importedCompany, importedScope;
        java.util.ArrayList<Asset> records;
        GuidanceRun savedGuidance;
        org.json.JSONObject history;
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
        if(demo()||company==null||statuses==null)return null;
        Worksheet w=new Worksheet();
        w.bookmark=reviewBookmark;
        w.size=sizeIndex();w.sector=sectorIndex();w.full=showEverything.isChecked();w.activities=extras.clone();
        w.company=company.getText().toString();w.domain=domain.getText().toString();w.auditName=auditName;
        w.history=historyMatchesCurrent()?historicalRun:null;
        w.language=effectiveLanguage;w.observation=observation;w.authorized=permission.isChecked();
        w.checking=!check.isEnabled();w.needsRecheck=result.getText().toString().equals(t(R.string.language_recheck));
        w.scope=scope.getText().toString();w.scopeAuthorized=scopeAuthorized.isChecked();
        w.imported=imported;w.importedCompany=importedCompany;w.importedScope=importedScope;w.records=records;
        w.assetNotes=new String[assetNotes.length];w.assetStates=new int[assetStates.length];
        for(int i=0;i<assetStates.length;i++){w.assetNotes[i]=assetNotes[i].getText().toString();w.assetStates[i]=assetStates[i].getSelectedItemPosition();}
        if(guidance!=null&&guidance.next>0){
            // Preserve a review-only copy, including original scope even if fields changed.
            try{w.savedGuidance=decodeGuidance(encodeGuidance(guidance),guidance.company,guidance.scope,guidance.domain);}catch(Exception ignored){}
        }
        w.notes=new String[evidence.length];w.states=new int[statuses.length];
        for(int i=0;i<statuses.length;i++){w.marked.set(i,reviewMarks[i].isChecked());w.notes[i]=evidence[i].getText().toString();w.states[i]=statuses[i].getSelectedItemPosition();}
        return w;
    }
    private void restoreWorksheet(){
        Object old=getLastNonConfigurationInstance();
        if(!(old instanceof Worksheet))return;
        applyWorksheet((Worksheet)old);
    }
    private void applyWorksheet(Worksheet w){
        clearReviewReturn();
        if(guidance!=null){guidance.stopped=true;guidance=null;if(guidanceDialog!=null)guidanceDialog.dismiss();}
        auditName=w.auditName;historicalRun=w.history;osvResults.clear();nvdResults.clear();autoAuditLast=null;scopeRevision++;
        invalidateHttps();
        company.setText(w.company);domain.setText(w.domain);permission.setChecked(w.authorized);
        scope.setText(w.scope);scopeAuthorized.setChecked(w.scopeAuthorized);guidance=w.savedGuidance;
        imported=w.imported;importedCompany=w.importedCompany;importedScope=w.importedScope;if(w.records!=null)records=w.records;refreshEvidence();updateRecords();
        if(w.assetStates!=null)for(int i=0;i<Math.min(assetStates.length,w.assetStates.length);i++){assetStates[i].setSelection(Math.max(0,w.assetStates[i]));assetNotes[i].setText(w.assetNotes[i]);}
        for(int i=0;i<Math.min(statuses.length,w.states.length);i++){statuses[i].setSelection(Math.max(0,w.states[i]));evidence[i].setText(w.notes[i]);reviewMarks[i].setChecked(w.marked.get(i));}
        extras=w.activities.clone();
        sizeChoice.setSelection(w.size);sectorChoice.setSelection(w.sector);showEverything.setChecked(w.full);
        refreshProfile();
        ReviewBookmark saved=w.bookmark;
        if(saved!=null&&controlCards[saved.index].getVisibility()==View.VISIBLE
                &&(!saved.markedOnly||w.marked.get(saved.index))
                &&ReviewIndex.includes(saved.filter,w.states[saved.index],ReviewIndex.hasNote(w.notes[saved.index]),w.marked.get(saved.index))){
            selectReviewResult(saved.index,saved.filter,saved.markedOnly,"",
                new ReviewIndex.Order(w.states,saved.issuesFirst),false);
        }
        // Technical observations require a fresh authorized check after restoration.
        if(w.checking||w.needsRecheck||!w.observation.isEmpty()){
            observation="";result.setText(R.string.language_recheck);
        }
    }
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private String t(int id){return getString(id);}
    private android.graphics.drawable.GradientDrawable surface(int fill,int outline,int radius){
        android.graphics.drawable.GradientDrawable d=new android.graphics.drawable.GradientDrawable();
        d.setColor(fill);d.setCornerRadius(dp(radius));if(outline!=0)d.setStroke(dp(1),outline);return d;
    }
    private LinearLayout.LayoutParams verticalParams(int top,int bottom){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(top);lp.bottomMargin=dp(bottom);return lp;
    }
    private void bold(TextView v){v.setTypeface(android.graphics.Typeface.create("sans-serif-medium",android.graphics.Typeface.NORMAL));}
    private void accessibleHeading(TextView v){if(Build.VERSION.SDK_INT>=28)v.setAccessibilityHeading(true);}
    private LinearLayout paperPanel(){
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(surface(WHITE,LINE,12));panel.setPadding(dp(12),dp(12),dp(12),dp(12));
        pageRoot.addView(panel,verticalParams(0,12));return panel;
    }
    private void section(int title){section(title,++sectionNumber);}
    private void section(int title,int number){
        content=paperPanel();
        TextView heading=new TextView(this);heading.setText(String.format(Locale.ROOT,"%02d  ·  %s",number,t(title)));
        heading.setTextColor(WHITE);heading.setTextSize(18);bold(heading);accessibleHeading(heading);
        heading.setPadding(dp(12),dp(12),dp(12),dp(12));heading.setBackground(surface(NAVY,0,8));
        content.addView(heading,verticalParams(0,8));
        View rule=new View(this);rule.setBackgroundColor(TEAL);content.addView(rule,new LinearLayout.LayoutParams(-1,dp(2)));
    }
    private void item(LinearLayout section){
        content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);
        content.setBackground(surface(0xfff7fafc,LINE,8));content.setPadding(dp(10),dp(8),dp(10),dp(8));
        section.addView(content,verticalParams(8,0));
    }
    private void label(String text,int size){
        TextView v=new TextView(this);v.setText(text);v.setTextSize(size);v.setTextColor(size>=16?NAVY:MUTED);
        v.setLineSpacing(dp(2),1.05f);v.setPadding(0,dp(8),0,dp(5));
        if(size>=16){bold(v);accessibleHeading(v);}content.addView(v);
    }
    private void infoPanel(TextView view){
        view.setTextColor(INK);view.setTextSize(14);view.setLineSpacing(dp(2),1.05f);
        view.setPadding(dp(12),dp(10),dp(12),dp(10));view.setBackground(surface(0xffeaf3f7,LINE,8));
        view.setLayoutParams(verticalParams(6,6));
    }
    private void styleField(EditText e){
        android.graphics.drawable.StateListDrawable bg=new android.graphics.drawable.StateListDrawable();
        bg.addState(new int[]{android.R.attr.state_focused},surface(WHITE,TEAL,8));
        bg.addState(new int[0],surface(WHITE,LINE,8));
        e.setBackgroundTintList(null);e.setBackground(bg);e.setTextColor(INK);e.setHintTextColor(MUTED);e.setTextSize(15);
        e.setMinHeight(dp(48));e.setPadding(dp(12),dp(10),dp(12),dp(10));e.setLayoutParams(verticalParams(4,4));
    }
    private void styleSpinner(Spinner s){
        s.setBackgroundTintList(android.content.res.ColorStateList.valueOf(TEAL));s.setMinimumHeight(dp(48));
        s.setLayoutParams(verticalParams(2,4));
    }
    private ArrayAdapter<String> styledChoices(String[] values){
        ArrayAdapter<String> a=new ArrayAdapter<String>(this,android.R.layout.simple_spinner_item,values){
            private View style(View view){
                if(view instanceof TextView){TextView t=(TextView)view;t.setTextColor(INK);t.setTextSize(15);t.setSingleLine(false);
                    t.setMaxLines(Integer.MAX_VALUE);t.setEllipsize(null);t.setMinHeight(dp(48));t.setGravity(android.view.Gravity.CENTER_VERTICAL|android.view.Gravity.START);
                    t.setPadding(dp(10),dp(8),dp(10),dp(8));}
                return view;
            }
            @Override public View getView(int position,View convertView,android.view.ViewGroup parent){return style(super.getView(position,convertView,parent));}
            @Override public View getDropDownView(int position,View convertView,android.view.ViewGroup parent){return style(super.getDropDownView(position,convertView,parent));}
        };
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);return a;
    }
    private void styleButton(Button b,int id){
        boolean destructive=id==R.string.vault_delete||id==R.string.import_clear||id==R.string.record_delete;
        boolean primary=id==R.string.auto_title||id==R.string.priority_title||id==R.string.guidance_title||id==R.string.audit_new||id==R.string.check||id==R.string.vault_save||id==R.string.pdf_title||id==R.string.risk_title;
        int fill=destructive?0xfffff5f4:primary?NAVY:0xffeaf3f7;
        int fg=destructive?0xff9a302e:primary?WHITE:NAVY;
        int outline=destructive?0xffe2bcb8:primary?0:LINE;
        android.graphics.drawable.StateListDrawable states=new android.graphics.drawable.StateListDrawable();
        states.addState(new int[]{-android.R.attr.state_enabled},surface(0xffe4e9ed,LINE,8));
        states.addState(new int[0],surface(fill,outline,8));
        b.setBackgroundTintList(null);b.setBackground(new android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(primary?0x33ffffff:0x22006891),states,surface(WHITE,0,8)));
        b.setTextColor(new android.content.res.ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled},new int[0]},new int[]{0xff64748b,fg}));
        b.setAllCaps(false);b.setTextSize(14);bold(b);b.setStateListAnimator(null);
        b.setMinHeight(dp(64));b.setMinimumHeight(dp(64));b.setMinWidth(0);b.setMinimumWidth(0);
        b.setSingleLine(false);b.setMaxLines(Integer.MAX_VALUE);b.setEllipsize(null);b.setPadding(dp(8),dp(9),dp(8),dp(9));
    }
    private Button button(int text,View.OnClickListener action){
        Button b=new Button(this);b.setText(text);styleButton(b,text);b.setOnClickListener(action);content.addView(b,verticalParams(6,4));return b;
    }
    private void buttonRow(int[] titles,View.OnClickListener... actions){
        if(titles.length!=actions.length||titles.length==0)throw new IllegalArgumentException();
        int columns=getResources().getConfiguration().fontScale>=1.5f||getResources().getConfiguration().screenWidthDp<320?1:
            getResources().getConfiguration().fontScale>=1.25f?2:3;
        for(int start=0;start<titles.length;start+=columns){
            LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);row.setBaselineAligned(false);
            for(int k=0;k<columns;k++){
                int i=start+k;View view;
                if(i<titles.length){Button bt=new Button(this);bt.setText(titles[i]);styleButton(bt,titles[i]);bt.setOnClickListener(actions[i]);view=bt;}
                else view=new View(this);
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,1f);lp.setMarginStart(dp(k==0?0:4));lp.setMarginEnd(dp(k==columns-1?0:4));
                row.addView(view,lp);
            }
            content.addView(row,verticalParams(5,5));
        }
    }
    private String[] fieldHelpTexts;
    private Button guideButton(boolean asset,int index,String title){
        Button b=new Button(this);styleButton(b,R.string.help);
        b.setText("📖");b.setTextSize(18);b.setPadding(0,0,0,0);
        b.setMinWidth(0);b.setMinimumWidth(0);b.setContentDescription(t(R.string.guide_title)+" · "+title);
        b.setTooltipText(t(R.string.guide_title));
        b.setOnClickListener(v->showGuide(asset,index,title));return b;
    }
    private TextView guideText(LinearLayout panel,String value,boolean heading){
        TextView text=new TextView(this);text.setTextColor(heading?NAVY:INK);
        text.setTextSize(heading?17:15);text.setLineSpacing(dp(2),1.05f);
        if(heading){bold(text);accessibleHeading(text);}else text.setTextIsSelectable(true);
        text.setText(value);panel.addView(text,verticalParams(8,4));return text;
    }
    private void showGuide(boolean asset,int index,String title){
        int[] entry=(asset?AuditGuides.ASSETS:AuditGuides.CONTROLS)[index];
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(18),dp(6),dp(18),dp(12));
        guideText(panel,title,true);
        guideText(panel,getResources().getStringArray(R.array.guide_modules)[entry[0]],false);
        if(entry[0]==0||entry[0]==9||entry[0]==13||entry[0]==5){
            guideText(panel,t(R.string.field_help_example),true);
            String example=switch(entry[0]){
                case 0 -> "VLAN 10 (APP) → VLAN 20 (DB) · TCP 5432 ✓\nVLAN 30 (Guest) → VLAN 20 (DB) ✕\nOPNsense · APP / in / Pass / TCP / APP-01 → DB-01:5432\nUbuntu · DB-01 / UFW · TCP 5432 ← APP-01 (192.0.2.10)\nufw --dry-run allow proto tcp from 192.0.2.10 to any port 5432";
                case 9 -> "Kubernetes · securityContext\n  runAsNonRoot: true\n  allowPrivilegeEscalation: false\n  capabilities:\n    drop: [ALL]\n  seccompProfile:\n    type: RuntimeDefault";
                case 5 -> "Airflow · DAG → conn_id: warehouse_ro → Secrets Backend → DB (SELECT)";
                default -> "GitHub Actions · workflow\npermissions:\n  contents: read\n\nCI → test → approval → production";
            };
            guideText(panel,example,false);
        }
        guideText(panel,t(R.string.guide_verify),false);
        guideText(panel,t(R.string.field_help_example)+" · "+t(asset?R.string.asset_note:R.string.evidence),true);
        guideText(panel,getResources().getStringArray(asset?R.array.field_help_asset_examples:R.array.field_help_control_examples)[index],false);
        guideText(panel,t(R.string.guide_external),true);
        CheckBox firefox=new CheckBox(this);
        firefox.setText(t(R.string.guide_firefox));firefox.setTextColor(INK);
        firefox.setChecked(true);
        panel.addView(firefox,verticalParams(4,4));
        View hint=guideText(panel,t(R.string.guide_translate),false);
        hint.setVisibility(firefox.isChecked()?View.VISIBLE:View.GONE);
        firefox.setOnCheckedChangeListener((button,enabled)->{
            hint.setVisibility(enabled?View.VISIBLE:View.GONE);
        });
        int previousSection=0;
        for(int i=1;i<entry.length;i++){
            int source=entry[i];String url=AuditGuides.URLS[source];
            int section=AuditGuides.section(source);
            if(section!=previousSection){
                guideText(panel,t(section),true);
                previousSection=section;
            }
            Button link=new Button(this);styleButton(link,R.string.help);link.setAllCaps(false);
            link.setText(AuditGuides.LABELS[source]+" ↗");
            link.setOnClickListener(v->{
                if(firefox.isChecked()){
                    try{
                        startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)).setPackage("org.mozilla.firefox"));
                        return;
                    }catch(android.content.ActivityNotFoundException|SecurityException unavailable){
                        android.widget.Toast.makeText(this,t(R.string.guide_fallback),android.widget.Toast.LENGTH_LONG).show();
                    }
                }
                try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}
                catch(android.content.ActivityNotFoundException|SecurityException ex){
                    TextView address=new TextView(this);infoPanel(address);address.setText(url);address.setTextIsSelectable(true);
                    new AlertDialog.Builder(this).setTitle(AuditGuides.LABELS[source]).setView(address).setPositiveButton(android.R.string.ok,null).show();
                }
            });
            panel.addView(link,verticalParams(4,4));
        }
        ScrollView scroll=new ScrollView(this);scroll.addView(panel);
        showWorksheetDialog(new AlertDialog.Builder(this).setTitle(R.string.guide_title).setView(scroll).setPositiveButton(android.R.string.ok,null).create());
    }
    private void addFieldHelp(LinearLayout panel,View field,String title,int index,String exampleOverride){
        addFieldHelp(panel,field,title,index,exampleOverride,-1);
    }
    private void addFieldHelp(LinearLayout panel,View field,String title,int index,String exampleOverride,int guide){
        if(fieldHelpTexts==null)fieldHelpTexts=getResources().getStringArray(R.array.field_help_texts);
        String[] parts=fieldHelpTexts[index].split("\\|",2);
        String example=exampleOverride==null?parts[1]:exampleOverride;
        LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        row.setBaselineAligned(false);
        LinearLayout.LayoutParams fieldParams=new LinearLayout.LayoutParams(0,-2,1f);
        row.addView(field,fieldParams);
        Button help=new Button(this);help.setText("?");styleButton(help,R.string.help);
        help.setTextSize(20);help.setMinHeight(dp(48));help.setMinimumHeight(dp(48));help.setPadding(0,0,0,0);
        help.setContentDescription(getString(R.string.field_help_access,title));
        help.setOnClickListener(v->{boolean unknown=index==32&&field instanceof Spinner&&((Spinner)field).getSelectedItemPosition()==0;
            showFieldHelp(title,parts[0],unknown?null:example,field instanceof EditText&&!unknown);});
        LinearLayout.LayoutParams helpParams=new LinearLayout.LayoutParams(dp(48),dp(48));helpParams.setMarginStart(dp(6));
        if(field instanceof EditText){
            Button choices=new Button(this);choices.setText("▾");styleButton(choices,R.string.help);
            choices.setTextSize(20);choices.setMinHeight(dp(48));choices.setMinimumHeight(dp(48));choices.setPadding(0,0,0,0);
            choices.setContentDescription(getString(R.string.field_choices_access,title));
            choices.setOnClickListener(v->chooseFieldExample((EditText)field,title,index,example));
            LinearLayout.LayoutParams choiceParams=new LinearLayout.LayoutParams(dp(48),dp(48));choiceParams.setMarginStart(dp(6));
            row.addView(choices,choiceParams);
        }
        row.addView(help,helpParams);
        if(guide>=0){
            LinearLayout.LayoutParams guideParams=new LinearLayout.LayoutParams(dp(48),dp(48));guideParams.setMarginStart(dp(4));
            row.addView(guideButton(index==32,guide,title),guideParams);
        }
        panel.addView(row,verticalParams(3,3));
    }
    // Only editable fields receive this selector. Existing native spinners and
    // consent checkboxes remain unchanged. Examples are not verified findings.
    private String[] fieldExamples(int index,String title,String example){
        int[] editable={0,1,2,3,4,5,7,8,9,12,13,15,16,19,20,21};
        int group=-1;for(int i=0;i<editable.length;i++)if(editable[i]==index){group=i;break;}
        if(group<0)throw new IllegalArgumentException("Unmapped editable field");
        String[] alternatives=getResources().getStringArray(R.array.field_choice_alternatives);
        boolean evidenceLike=index==3||index==4||index==15||index==16;
        String original=evidenceLike?t(R.string.field_help_example)+": "+example:example;
        String a=alternatives[group*2],b=alternatives[group*2+1];
        // Retain the localized, specific control or inventory title in templates.
        if(index==3||index==4){a=title+" — "+a;b=title+" — "+b;}
        String[] more=getResources().getStringArray(R.array.field_choice_more);
        String[] result=new String[9];
        result[0]=original;result[1]=a;result[2]=b;
        for(int i=0;i<6;i++){
            String value=more[group*6+i];
            result[i+3]=(index==3||index==4)?title+" — "+value:value;
        }
        return result;
    }
    private void chooseFieldExample(EditText field,String title,int index,String example){
        String[] values=fieldExamples(index,title,example);
        new AlertDialog.Builder(this).setTitle(getString(R.string.field_choices_access,title))
            .setItems(values,(dialog,selected)->{
                String next=values[selected];
                // Do not silently truncate examples for length-limited fields.
                for(android.text.InputFilter filter:field.getFilters()){
                    if(filter instanceof android.text.InputFilter.LengthFilter&&next.length()>((android.text.InputFilter.LengthFilter)filter).getMax()){
                        info(R.string.field_choices_title,t(R.string.field_choices_too_long));return;
                    }
                }
                new AlertDialog.Builder(this).setTitle(R.string.field_choices_insert)
                    .setMessage(t(R.string.field_choices_warning)+"\n\n"+next)
                    .setNegativeButton(android.R.string.cancel,null)
                    .setPositiveButton(R.string.field_choices_insert,(confirm,which)->{
                        if(!alive()||!field.isAttachedToWindow()||!field.isEnabled())return;
                        field.setText(next);field.setSelection(field.getText().length());
                    }).show();
            }).setNegativeButton(android.R.string.cancel,null).show();
    }
    private void showFieldHelp(String title,String explanation,String example,boolean copyAllowed){
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(18),dp(10),dp(18),dp(10));
        TextView description=new TextView(this);description.setText(explanation);
        description.setTextColor(INK);description.setTextSize(16);description.setTextIsSelectable(true);
        description.setLineSpacing(dp(2),1.05f);panel.addView(description,verticalParams(2,8));
        if(example!=null){TextView heading=new TextView(this);heading.setText(R.string.field_help_example);heading.setTextColor(NAVY);
            heading.setTextSize(16);bold(heading);accessibleHeading(heading);panel.addView(heading,verticalParams(4,4));
            TextView sample=new TextView(this);sample.setText(example);infoPanel(sample);sample.setTextIsSelectable(true);panel.addView(sample);
            if(copyAllowed)aiButton(panel,R.string.field_help_copy_example,v->copyHelpText(example));}
        ScrollView scroll=new ScrollView(this);scroll.addView(panel);
        new AlertDialog.Builder(this).setTitle(title).setView(scroll).setPositiveButton(android.R.string.ok,null).show();
    }
    private void copyHelpText(String example){
        // Only the bundled fictional example is copied; no field value or audit evidence.
        android.content.ClipboardManager clipboard=(android.content.ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE);
        if(clipboard==null){Toast.makeText(this,R.string.field_help_copy_error,Toast.LENGTH_SHORT).show();return;}
        try{
            clipboard.setPrimaryClip(android.content.ClipData.newPlainText(t(R.string.field_help_example),example));
            // Android 13+ already displays the system clipboard confirmation.
            if(Build.VERSION.SDK_INT<33)Toast.makeText(this,R.string.field_help_copied,Toast.LENGTH_SHORT).show();
        }catch(RuntimeException e){Toast.makeText(this,R.string.field_help_copy_error,Toast.LENGTH_SHORT).show();}
    }
    private EditText edit(int hint){return editWithHelp(hint,t(hint),null);}
    private EditText editWithHelp(int hint,String title,String example){
        EditText e=new EditText(this);e.setHint(hint);e.setSingleLine(true);e.setSaveEnabled(false);e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);styleField(e);
        addFieldHelp(content,e,title,fieldHelpIndex(hint),example);return e;
    }

    private boolean demo(){return this instanceof DemoActivity;}
    private EditText demoField(String title,String value){
        label(title,16);
        EditText field=new EditText(this);styleField(field);field.setText(value);
        field.setKeyListener(null);field.setTextIsSelectable(true);field.setContentDescription(title);
        content.addView(field);return field;
    }
    private Spinner demoState(String title,String[] choices,int index,boolean asset,int guideIndex){
        Spinner field=new Spinner(this);field.setAdapter(styledChoices(choices));styleSpinner(field);
        field.setSelection(index);field.setEnabled(false);field.setContentDescription(title+" · "+choices[index]);
        LinearLayout row=new LinearLayout(this);row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        row.addView(field,new LinearLayout.LayoutParams(0,-2,1f));
        row.addView(guideButton(asset,guideIndex,title),new LinearLayout.LayoutParams(dp(48),dp(48)));
        content.addView(row);return field;
    }
    private void demoReport(int title,String body){
        TextView view=new TextView(this);infoPanel(view);view.setTextIsSelectable(true);view.setText(body);
        ScrollView scroll=new ScrollView(this);scroll.addView(view);
        new AlertDialog.Builder(this).setTitle("DEMO · "+t(title)).setView(scroll).setPositiveButton(android.R.string.ok,null).show();
    }
    private void demoActions(){
        buttonRow(new int[]{R.string.risk_title,R.string.priority_title,R.string.pdf_report},
            v->riskDashboard(),v->{StringBuilder out=new StringBuilder();appendPriorities(out);demoReport(R.string.priority_title,out.toString());},
            v->previewReport());
        buttonRow(new int[]{R.string.pdf_title,R.string.row_share,R.string.demo_exit},v->exportPdf(),v->share(),v->finish());
    }
    private static final String[] DEMO_NAMES={
        "Ventalis Data","Brisa Market","Marblau Hotel","Clínica Llevant","Escola Tramuntana",
        "Núvol Motors","Pedra Obres","Ruta Nord","Delta Finances","Ponent Consultors",
        "Codi Blau","Mirall Analytics","Vila Nova","Verd Reg","Sol Xarxes","Fundació Estel",
        "Taller Roda","Habitat Mar","Club Cim","Ona Edicions","Camp Aliments","Espai Lluna"
    };
    private static final String[] DEMO_PRODUCTS={
        "Luma Portal","Luma Checkout","Luma Booking","Luma Care","Luma Campus",
        "Luma Factory","Luma Plans","Luma Fleet","Luma Ledger","Luma Clients",
        "Luma Deploy","Luma Insights","Luma Citizen","Luma Irrigation","Luma Grid","Luma Donors",
        "Luma Diagnostics","Luma Realty","Luma Members","Luma Studio","Luma Trace","Luma Calendar"
    };
    private Spinner demoChoice(LinearLayout panel,int title,int entries,int initial){
        TextView heading=new TextView(this);
        heading.setText(title);heading.setTextColor(INK);panel.addView(heading);
        Spinner choice=new Spinner(this);
        choice.setContentDescription(t(title));
        choice.setAdapter(styledChoices(getResources().getStringArray(entries)));
        styleSpinner(choice);choice.setSelection(initial);
        panel.addView(choice,new LinearLayout.LayoutParams(-1,-2));
        return choice;
    }
    private String demoScale(int size){
        String sizeLabel=getResources().getStringArray(R.array.company_sizes)[size];
        return size==0?sizeLabel:sizeLabel+" · "+getString(R.string.demo_scale,
            new int[]{0,1,4,18}[size],new int[]{0,24,160,1250}[size]);
    }
    static final int DEMO_PROFILE=418;
    private String profileDescription(int size,int sector){
        return getResources().getStringArray(R.array.company_sectors)[sector]+"\n"
            +getResources().getStringArray(R.array.company_sizes)[size];
    }
    private void confirmDemoProfile(Intent result){
        int size=java.util.Arrays.asList(CompanyProfile.SIZES).indexOf(result.getStringExtra("demoSize"));
        int sector=java.util.Arrays.asList(CompanyProfile.SECTORS).indexOf(result.getStringExtra("demoSector"));
        confirmDemoProfile(size,sector,null);
    }
    private void confirmDemoProfile(int size,int sector,AlertDialog picker){
        if(size<0||sector<0||size>=CompanyProfile.SIZES.length||sector>=CompanyProfile.SECTORS.length)return;
        if(worksheetBusy()){info(R.string.vault_title,t(R.string.vault_busy));return;}
        String message=t(R.string.demo_current)+"\n"+profileDescription(sizeIndex(),sectorIndex())
            +"\n\n"+t(R.string.demo_proposed)+"\n"+profileDescription(size,sector)
            +"\n\n"+t(R.string.demo_explain)+"\n\n"+worksheetPriorities(sector)
            +"\n\n"+profileImpact(size,sector);
        AlertDialog comparison=showSearchDialog(new AlertDialog.Builder(this).setTitle(R.string.demo_apply)
            .setNegativeButton(android.R.string.cancel,null)
            .setPositiveButton(R.string.demo_apply,(d,w)->{
                if(worksheetBusy()){info(R.string.vault_title,t(R.string.vault_busy));return;}
                if(picker!=null)picker.dismiss();
                sizeChoice.setSelection(size);
                sectorChoice.setSelection(sector);
                refreshProfile();
                profileCount.requestRectangleOnScreen(new android.graphics.Rect(0,0,profileCount.getWidth(),profileCount.getHeight()));
            }),message,R.string.demo_search);
        if(picker!=null)comparison.setOnDismissListener(d->{
            if(picker.isShowing()&&currentWorksheetDialog()==comparison)
                worksheetDialog=new java.lang.ref.WeakReference<>(picker);
        });
    }
    private String demoPriorities(int sector,int[] states){
        StringBuilder focus=new StringBuilder(t(R.string.demo_focus));
        for(int i:CompanyProfile.priorities(sector)){
            focus.append("\n").append(i+1).append(". ").append(controls[i])
                .append(" · ").append(stateLabels[states[i]]);
        }
        return focus.toString();
    }
    private void chooseDemo(){
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(18),dp(12),dp(18),dp(8));
        Spinner sector=demoChoice(panel,R.string.profile_sector,R.array.company_sectors,sectorIndex());
        Spinner size=demoChoice(panel,R.string.profile_size,R.array.company_sizes,sizeIndex());
        TextView preview=new TextView(this);preview.setTextColor(INK);preview.setTextSize(16);
        sector.setTag("demo-sector");
        size.setTag("demo-size");
        preview.setTextIsSelectable(true);
        preview.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        panel.addView(preview);
        Runnable refresh=()->{
            int index=sector.getSelectedItemPosition(),scale=size.getSelectedItemPosition();
            if(index<0||scale<0)return;
            int[] states=CompanyProfile.demoStates(scale,index);
            int assessed=0;
            for(int state:states)if(state>=1&&state<=3)assessed++;
            preview.setText(DEMO_NAMES[index]+" · "+DEMO_PRODUCTS[index]+"\n"+demoScale(scale)+"\n"
                +getString(R.string.evidence_coverage,assessed,states.length)+"\n\n"
                +getResources().getStringArray(R.array.sector_questions)[index]+"\n\n"+demoPriorities(index,states));
        };
        AdapterView.OnItemSelectedListener changed=new AdapterView.OnItemSelectedListener(){
            public void onNothingSelected(AdapterView<?> parent){}
            public void onItemSelected(AdapterView<?> parent,View view,int position,long id){refresh.run();}
        };
        sector.setOnItemSelectedListener(changed);
        size.setOnItemSelectedListener(changed);
        refresh.run();
        ScrollView scroll=new ScrollView(this);scroll.addView(panel);
        AlertDialog picker=new AlertDialog.Builder(this).setTitle(R.string.demo_banner).setView(scroll)
            .setNegativeButton(android.R.string.cancel,null)
            .setPositiveButton(R.string.demo_load,(dialog,which)->{
                if(worksheetBusy()){info(R.string.vault_title,t(R.string.vault_busy));return;}
                startActivityForResult(new Intent(this,DemoActivity.class)
                    .putExtra("demoSector",CompanyProfile.SECTORS[sector.getSelectedItemPosition()])
                    .putExtra("demoSize",CompanyProfile.SIZES[size.getSelectedItemPosition()]),DEMO_PROFILE);
            }).create();
        Button compare=new Button(this);
        compare.setAllCaps(false);compare.setText(R.string.demo_compare);styleButton(compare,R.string.demo_compare);
        compare.setOnClickListener(v->confirmDemoProfile(size.getSelectedItemPosition(),sector.getSelectedItemPosition(),picker));
        panel.addView(compare,panel.indexOfChild(preview),verticalParams(4,8));
        showWorksheetDialog(picker);
    }
    private void buildDemo(){
        int sector=CompanyProfile.index(CompanyProfile.SECTORS,getIntent().getStringExtra("demoSector"));
        int size=CompanyProfile.index(CompanyProfile.SIZES,getIntent().getStringExtra("demoSize"));
        String business=DEMO_NAMES[sector];
        String host=sector==0?"portal.ventalis.example":"portal."+CompanyProfile.SECTORS[sector].replace('_','-')+".example";
        String sectorLabel=getResources().getStringArray(R.array.company_sectors)[sector];
        String scale=demoScale(size);
        String[] data=getResources().getStringArray(R.array.demo_case);
        String[] ids={"NET-01","SRV-01","PC-01","CLOUD-01","DB-01","PIPE-01","IAM-01","MAIL-01","APP-01","K8S-01","BKP-01","MON-01"};
        String[] products={"Luma Mesh","Luma Core","Luma Desk","Luma Cloud","Luma Store","Luma Flow","Luma Access","Luma Mail","Luma Portal","Luma Cluster","Luma Vault","Luma Watch"};
        String[] owners={"Laia Vidal","Jan Soler","Mia Serra","Jan Soler","Nora Font","Nora Font","Laia Vidal","Mia Serra","Nora Font","Jan Soler","Jan Soler","Mia Serra"};
        int[] categories={4,6,4,5,4,4,10,11,1,11,4,3,2,0,0,0,1,2,6,7,3,9,8,8,1,11,11,6,5,10};
        int[] states=CompanyProfile.demoStates(size,sector);
        int[] failed={1,6,9};
        String[] severity={"high","critical","medium"};
        java.time.LocalDate today=java.time.LocalDate.now();
        controls=getResources().getStringArray(R.array.controls);
        stateLabels=getResources().getStringArray(R.array.states);
        assetCategories=getResources().getStringArray(R.array.asset_categories);
        assetStateLabels=getResources().getStringArray(R.array.asset_states);
        criticalities=getResources().getStringArray(R.array.record_criticalities);
        remediationStates=getResources().getStringArray(R.array.fix_states);
        severityLabels=getResources().getStringArray(R.array.import_severities);
        reviewLabels=getResources().getStringArray(R.array.import_reviews);
        String[] notes=getResources().getStringArray(R.array.field_help_control_examples);
        label(t(R.string.demo_banner),20);label(business+" · "+host,16);
        String scopeText=data[0];
        if(sector!=0||size!=0){
            String question=getResources().getStringArray(R.array.sector_questions)[sector];
            scopeText=sectorLabel+"\n"+scale+"\n"+question;
            label(scopeText,16);
            products[8]=DEMO_PRODUCTS[sector];
            if(size!=0){
                for(int i=0;i<states.length;i++)if(states[i]==0)notes[i]=stateLabels[0];
                String[] team={"Laia Vidal","Jan Soler","Mia Serra","Nora Font","Pol Mas"};
                int teamSize=size==1?1:size==2?3:5;
                for(int i=0;i<owners.length;i++)owners[i]=team[i%teamSize];
            }
            if(sector!=0){
                for(int index:CompanyProfile.priorities(sector)){
                    if(states[index]==0){
                        notes[index]=data[7]+" · "+products[8]+" · "+controls[index];
                    }
                }
            }
        }
        label(demoPriorities(sector,states),15);
        summary=new TextView(this);infoPanel(summary);content.addView(summary);
        demoActions();
        button(R.string.demo_apply,v->{
            setResult(RESULT_OK,new Intent().putExtra("demoSector",CompanyProfile.SECTORS[sector])
                .putExtra("demoSize",CompanyProfile.SIZES[size]));
            finish();
        });
        section(R.string.ui_identification);
        company=demoField(t(R.string.company),business);
        domain=demoField(t(R.string.domain),host);
        scope=demoField(t(R.string.enterprise_scope),scopeText);
        // Display-only worksheet. No authorization is copied from or granted to the live activity.
        permission=new CheckBox(this);scopeAuthorized=new CheckBox(this);
        scopeAuthorized.setChecked(true);scopeAuthorized.setEnabled(false);
        observation="DEMO · HTTPS · "+host+" · HTTP 200 · TLS 1.3";
        label(observation,15);
        importedCompany=company.getText().toString();importedScope=scope.getText().toString();
        section(R.string.enterprise_inventory);
        assetNotes=new EditText[ids.length];assetStates=new Spinner[ids.length];
        LinearLayout inventory=content;
        for(int i=0;i<ids.length;i++){
            Asset a=new Asset(importedCompany,importedScope);
            a.name=ids[i];a.product=products[i];a.version="4."+(i+1)+".2";a.category=i;
            a.criticality=(i==10||i==6||i==4)?4:i==2?2:3;a.owner=owners[i];
            a.identityDate=today.toString();a.identityEvidence="DEMO · INV-01 / "+a.name;
            records.add(a);item(inventory);label(assetCategories[i],16);
            assetStates[i]=demoState(assetCategories[i],assetStateLabels,1,true,i);
            assetNotes[i]=demoField(t(R.string.asset_note),a.name+" · "+a.product+" "+a.version+"\n"+a.owner+" · "+criticalities[a.criticality]);
        }
        section(R.string.record_title);
        label(getString(R.string.record_count,records.size()),16);
        button(R.string.record_title,v->{StringBuilder out=new StringBuilder();appendRecords(out);demoReport(R.string.record_title,out.toString());});
        try{
            org.json.JSONArray rows=new org.json.JSONArray();
            for(int j=0;j<failed.length;j++){
                int i=failed[j];notes[i]=data[1+2*j];
                rows.put(new org.json.JSONObject().put("asset",ids[categories[i]]).put("title",notes[i])
                    .put("severity",severity[j]).put("reference","DEMO-"+(i+1)+" · "+controls[i]));
            }
            String json=new org.json.JSONObject().put("format","itsecq-evidence-v1").put("source",business+" DEMO")
                .put("findings",rows).toString();
            imported=EvidenceImport.parse(new java.io.ByteArrayInputStream(json.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
            for(int j=0;j<failed.length;j++){
                EvidenceImport.Finding row=imported.findings.get(j);Asset a=records.get(categories[failed[j]]);
                row.assetId=a.id;row.review=2;row.remediation=j==2?0:1;row.action=data[2+2*j];row.responsible=a.owner;
                row.due=today.plusDays(new int[]{7,2,21}[j]).toString();row.retest=data[7]+" · "+a.name;
            }
        }catch(Exception invalid){info(R.string.demo_banner,t(R.string.import_error));return;}
        section(R.string.import_title);
        for(EvidenceImport.Finding row:imported.findings){
            label(severityLabels[row.severity]+" · "+row.asset+" · "+row.title,16);
            label(row.action+"\n"+row.responsible+" · "+row.due+" · "+remediationStates[row.remediation],15);
        }
        button(R.string.import_review,v->{StringBuilder out=new StringBuilder();appendEvidence(out);demoReport(R.string.import_title,out.toString());});
        section(R.string.checklist);
        statuses=new Spinner[controls.length];evidence=new EditText[controls.length];
        LinearLayout checklist=content;
        for(int i=0;i<controls.length;i++){
            item(checklist);label((i+1)+". "+controls[i],16);
            statuses[i]=demoState(controls[i],stateLabels,states[i],false,i);
            evidence[i]=demoField(t(R.string.evidence),ids[categories[i]]+" · "+notes[i]);
        }
        updateSummary();section(R.string.ui_reports,controls.length+1);label(t(R.string.demo_banner),18);
        label(summary.getText().toString(),16);demoActions();
    }
    String demoPreview(){
        if(!demo())throw new IllegalStateException();
        return reportText();
    }
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        if(!demo()){ai=new ChatGptClient(this);vault=new AuditVault(this);archive=new FolderArchive(this);}
        // Reduce accidental capture of sensitive audit notes. Sharing remains explicit.
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);
        pageRoot=new LinearLayout(this);pageRoot.setOrientation(LinearLayout.VERTICAL);pageRoot.setBackgroundColor(PAPER);
        pageRoot.setPadding(dp(14),dp(12),dp(14),dp(18));scroll.setBackgroundColor(PAPER);scroll.addView(pageRoot);setContentView(scroll);
        content=paperPanel();
        if(Build.VERSION.SDK_INT>=30){
            getWindow().setDecorFitsSystemWindows(false);
            scroll.setOnApplyWindowInsetsListener((v,insets)->{
                android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
                v.setPadding(bars.left,bars.top,bars.right,bars.bottom);return insets;
            });scroll.requestApplyInsets();
        }
        if(demo()){buildDemo();return;}
        modeButton=button(R.string.audit_mode,v->chooseMode());
        automaticButton=button(R.string.auto_start,v->startAutomaticWorkflow());updateMode();
        button(R.string.demo_load,v->{
            if(worksheetBusy()){info(R.string.vault_title,t(R.string.vault_busy));return;}
            chooseDemo();
        });
        ImageView brand=new ImageView(this);brand.setImageResource(R.drawable.itsecq_logo);brand.setContentDescription(t(R.string.app_name));
        brand.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams brandParams=new LinearLayout.LayoutParams(dp(164),dp(164));brandParams.gravity=android.view.Gravity.CENTER_HORIZONTAL;
        content.addView(brand,brandParams);
        TextView subtitle=new TextView(this);subtitle.setText(R.string.intro);subtitle.setTextColor(NAVY);subtitle.setTextSize(16);bold(subtitle);
        subtitle.setGravity(android.view.Gravity.CENTER);subtitle.setPadding(dp(8),0,dp(8),dp(12));content.addView(subtitle);
        section(R.string.ui_tools);
        feedStatus=new TextView(this);infoPanel(feedStatus);content.addView(feedStatus);updateFeedStatus();
        buttonRow(new int[]{R.string.feed_refresh,R.string.vendor_title},v->refreshFeeds(true),v->showVendorFeeds());
        buttonRow(new int[]{R.string.settings,R.string.help,R.string.manual_title},v->settings(),v->help(),v->showManual());
        button(R.string.audit_new,v->newAudit());
        buttonRow(new int[]{R.string.vault_save,R.string.vault_load,R.string.vault_delete},v->vaultAction(0),v->vaultAction(1),v->vaultAction(2));
        buttonRow(new int[]{R.string.recovery_title,R.string.portable_export,R.string.portable_import},v->chooseRecovery(),v->exportPortable(),v->choosePortable());
        buttonRow(new int[]{R.string.bundle_export,R.string.bundle_import},v->exportBundle(),v->chooseBundle());
        section(R.string.ui_identification);
        profileFields();
        label(t(R.string.company),16);company=edit(R.string.company);label(t(R.string.domain),16);domain=edit(R.string.domain);
        domain.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);
        permission=new CheckBox(this);permission.setText(R.string.permission);permission.setMinimumHeight(dp(48));addFieldHelp(content,permission,t(R.string.permission),fieldHelpIndex(R.string.permission),null);
        check=button(R.string.check,v->checkDomain());
        result=new TextView(this);result.setText(R.string.not_checked);result.setTextIsSelectable(true);infoPanel(result);content.addView(result);
        permission.setOnCheckedChangeListener((v,checked)->invalidateHttps());
        domain.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){scopeRevision++;permission.setChecked(false);invalidateHttps();}
            public void afterTextChanged(android.text.Editable e){}
        });
        section(R.string.enterprise_inventory);label(t(R.string.enterprise_notice),14);
        label(t(R.string.enterprise_scope),16);scope=edit(R.string.enterprise_scope);
        scopeAuthorized=new CheckBox(this);scopeAuthorized.setText(R.string.enterprise_authorization);scopeAuthorized.setMinimumHeight(dp(48));addFieldHelp(content,scopeAuthorized,t(R.string.enterprise_authorization),fieldHelpIndex(R.string.enterprise_authorization),null);
        archiveStatus=new TextView(this);infoPanel(archiveStatus);archiveStatus.setTextIsSelectable(true);content.addView(archiveStatus);refreshArchiveStatus();
        button(R.string.vault_save,v->vaultAction(0));
        scope.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){scopeRevision++;scopeAuthorized.setChecked(false);permission.setChecked(false);invalidateHttps();}
            public void afterTextChanged(android.text.Editable e){}
        });
        company.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){scopeRevision++;scopeAuthorized.setChecked(false);permission.setChecked(false);invalidateHttps();}
            public void afterTextChanged(android.text.Editable e){}
        });
        scopeAuthorized.setOnCheckedChangeListener((v,checked)->{scopeRevision++;if(!checked){permission.setChecked(false);invalidateHttps();}updateRecords();});
        assetCategories=getResources().getStringArray(R.array.asset_categories);
        assetStateLabels=getResources().getStringArray(R.array.asset_states);
        assetNotes=new EditText[assetCategories.length];assetStates=new Spinner[assetCategories.length];
        LinearLayout inventorySection=content;assetCards=new View[assetCategories.length];
        for(int i=0;i<assetCategories.length;i++){
            item(inventorySection);assetCards[i]=content;content.setTag("profile-asset-"+i);label(assetCategories[i],16);
            Spinner s=new Spinner(this);s.setContentDescription(assetCategories[i]);
            s.setAdapter(styledChoices(assetStateLabels));styleSpinner(s);addFieldHelp(content,s,assetCategories[i],32,null,i);assetStates[i]=s;
            assetNotes[i]=editWithHelp(R.string.asset_note,assetCategories[i]+": "+t(R.string.asset_note),assetCategories[i]+": "+getResources().getStringArray(R.array.field_help_asset_examples)[i]);assetNotes[i].setContentDescription(assetCategories[i]+": "+t(R.string.asset_note));
        }
        criticalities=getResources().getStringArray(R.array.record_criticalities);remediationStates=getResources().getStringArray(R.array.fix_states);
        section(R.string.record_title);label(t(R.string.record_notice),14);
        recordSummary=new TextView(this);infoPanel(recordSummary);content.addView(recordSummary);updateRecords();
        buttonRow(new int[]{R.string.sbom_title,R.string.collector_title},v->chooseSbom(),v->connectCollector());
        buttonRow(new int[]{R.string.record_manage,R.string.osv_title,R.string.nvd_title},v->manageRecords(),v->chooseOsv(),v->chooseNvd());
        buttonRow(new int[]{R.string.net_title,R.string.svc_title,R.string.identity_title},v->networkInventory(),v->browseServices(),v->reviewIdentities());
        button(R.string.risk_title,v->riskDashboard());
        section(R.string.import_title);label(t(R.string.import_notice),14);
        severityLabels=getResources().getStringArray(R.array.import_severities);
        reviewLabels=getResources().getStringArray(R.array.import_reviews);
        importedSummary=new TextView(this);infoPanel(importedSummary);content.addView(importedSummary);refreshEvidence();
        buttonRow(new int[]{R.string.import_pick,R.string.import_review,R.string.import_clear},v->chooseEvidence(),v->reviewEvidence(),v->clearEvidence());
        section(R.string.checklist);label(t(R.string.evidence_notice),14);
        controls=getResources().getStringArray(R.array.controls);
        stateLabels=getResources().getStringArray(R.array.states);
        statuses=new Spinner[controls.length];evidence=new EditText[controls.length];
        LinearLayout controlsSection=content;controlCards=new View[controls.length];
        sectorQuestions=new TextView[controls.length];
        reviewMarks=new CheckBox[controls.length];
        for(int i=0;i<controls.length;i++){
            item(controlsSection);controlCards[i]=content;content.setTag("profile-control-"+i);label((i+1)+". "+controls[i],16);
            TextView question=new TextView(this);
            infoPanel(question);question.setTextIsSelectable(true);question.setVisibility(View.GONE);
            sectorQuestions[i]=question;content.addView(question);
            CheckBox mark=new CheckBox(this);
            mark.setText(R.string.review_mark);mark.setMinimumHeight(dp(48));mark.setTextColor(INK);
            mark.setContentDescription(t(R.string.review_mark)+" · "+controls[i]);
            mark.setTag("review-mark-"+i);mark.setSaveEnabled(false);
            mark.setOnClickListener(v->{
                refreshProfile();
                // Removing a mark can hide this card under the active profile.
                if(reviewReturn!=null && reviewReturn.getParent()==v.getParent()
                        && ((View)v.getParent()).getVisibility()==View.GONE){
                    reviewReturn.performClick();
                    clearReviewReturn();
                }
            });
            reviewMarks[i]=mark;content.addView(mark);
            Spinner s=new Spinner(this);s.setTag("review-state-"+i);s.setContentDescription(controls[i]);s.setAdapter(styledChoices(stateLabels));styleSpinner(s);addFieldHelp(content,s,controls[i],33,null,i);statuses[i]=s;
            evidence[i]=editWithHelp(R.string.evidence,controls[i]+": "+t(R.string.evidence),getResources().getStringArray(R.array.field_help_control_examples)[i]);evidence[i].setContentDescription(controls[i]+": "+t(R.string.evidence));
            evidence[i].setTag("review-note-"+i);
        }
        section(R.string.ui_reports,controls.length+1);summary=new TextView(this);infoPanel(summary);content.addView(summary);
        summary.setTextIsSelectable(true);
        followUpReview=button(R.string.review_index,v->openReviewIndex(ReviewIndex.FOLLOW_UP));
        followUpReview.setTag("review-follow-up");
        incompleteReview=button(R.string.review_index,v->openReviewIndex(ReviewIndex.INCOMPLETE));
        incompleteReview.setTag("review-incomplete");
        reviewIssues=button(R.string.review_index,v->openReviewIndex(ReviewIndex.ISSUES));
        reviewIssues.setTag("review-issues");
        missingNotes=button(R.string.review_index,v->openReviewIndex(ReviewIndex.MISSING));
        missingNotes.setTag("review-missing");
        missingReasons=button(R.string.review_index,v->openReviewIndex(ReviewIndex.REASON));
        missingReasons.setTag("review-reasons");
        button(R.string.review_index,v->openReviewIndex(ReviewIndex.ALL));
        for(EditText e:evidence)e.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int b,int c){updateSummary();}public void afterTextChanged(android.text.Editable e){}});
        for(Spinner s:statuses)s.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onItemSelected(AdapterView<?> p,View v,int pos,long id){updateSummary();}
            public void onNothingSelected(AdapterView<?> p){}
        });
        Button preview=button(R.string.report_preview,v->previewReport());
        preview.setTag("report-preview");
        restoreWorksheet();refreshProfile();updateSummary();buttonRow(new int[]{R.string.guidance_title,R.string.corr_title,R.string.tech_title},v->guidanceSettings(),v->correlateEvidence(),v->showTechnical());button(R.string.auto_title,v->automaticAudit());button(R.string.priority_title,v->priorityQueue());button(R.string.delta_title,v->compareInventory());buttonRow(new int[]{R.string.history_title,R.string.evolution_title},v->showHistory(),v->compareAdvisories());buttonRow(new int[]{R.string.row_ollama,R.string.row_chatgpt,R.string.row_share},v->localAiDraft(),v->draftAi(),v->share());button(R.string.pdf_title,v->exportPdf());label(t(R.string.disclaimer),14);
        // Retained only in memory across configuration changes; process death clears evidence.
    }
    private EnumSet<CompanyProfile.Activity> extras=EnumSet.noneOf(CompanyProfile.Activity.class);
    private String activitySummary(){
        String[] labels=getResources().getStringArray(R.array.business_activities);
        java.util.List<String> selected=new java.util.ArrayList<>();
        for(CompanyProfile.Activity activity:extras)selected.add(labels[activity.ordinal()]);
        return String.join(" · ",selected);
    }
    private void chooseActivities(){
        CompanyProfile.Activity[] values=CompanyProfile.Activity.values();
        boolean[] checked=new boolean[values.length];
        for(CompanyProfile.Activity activity:extras)checked[activity.ordinal()]=true;
        new AlertDialog.Builder(this).setTitle(R.string.profile_activities)
            .setMultiChoiceItems(R.array.business_activities,checked,(dialog,i,on)->checked[i]=on)
            .setNegativeButton(android.R.string.cancel,null)
            .setPositiveButton(android.R.string.ok,(dialog,which)->{
                extras.clear();
                for(int i=0;i<values.length;i++)if(checked[i])extras.add(values[i]);
                refreshProfile();
            }).show();
    }
    private Spinner sizeChoice,sectorChoice;
    Spinner sizeSelector(){return sizeChoice;}
    Spinner sectorSelector(){return sectorChoice;}
    CheckBox fullSelector(){return showEverything;}
    boolean inventoryVisible(int index){return assetCards[index].getVisibility()==View.VISIBLE;}
    private CheckBox showEverything;
    private TextView profileCount;
    private LinearLayout profileLinks;
    private Button nextReview,markedReview;
    private CheckBox[] reviewMarks;
    private int nextReviewIndex=-1;
    private TextView[] sectorQuestions;
    private void jumpToControl(int index){
        if(index<0)return;
        View target=controlCards[index];
        android.graphics.Rect rect=new android.graphics.Rect();
        target.getDrawingRect(rect);
        pageRoot.offsetDescendantRectToMyCoords(target,rect);
        ((ScrollView)pageRoot.getParent()).smoothScrollTo(0,Math.max(0,rect.top-dp(8)));
        target.sendAccessibilityEvent(android.view.accessibility.AccessibilityEvent.TYPE_VIEW_FOCUSED);
    }
    // Only the last selected result keeps a link. Never persist search text in the worksheet.
    private Button reviewReturn;
    private LinearLayout reviewSteps;
    private Runnable refreshReviewSteps;
    private ReviewBookmark reviewBookmark;
    private Button resumeReview;
    private TextView reviewPosition;
    private Button reviewStep(int label,String tag){
        Button step=new Button(this);
        styleButton(step,label);step.setText(label);step.setTag(tag);
        reviewSteps.addView(step,new LinearLayout.LayoutParams(0,-2,1f));
        return step;
    }
    private void clearReviewReturn(){
        reviewBookmark=null;
        if(reviewReturn==null)return;
        LinearLayout card=(LinearLayout)reviewReturn.getParent();
        card.removeView(reviewPosition);
        reviewPosition=null;
        resumeReview.setOnClickListener(null);
        resumeReview.setVisibility(View.GONE);
        resumeReview.setText(R.string.review_resume);
        card.removeView(reviewSteps);
        card.removeView(reviewReturn);
        refreshReviewSteps=null;
        reviewSteps=null;
        reviewReturn=null;
    }
    private void selectReviewResult(int index,int filter,boolean marked,String query,ReviewIndex.Order order){
        selectReviewResult(index,filter,marked,query,order,true);
    }
    private void selectReviewResult(int index,int filter,boolean marked,String query,ReviewIndex.Order order,boolean scroll){
        clearReviewReturn();
        Button back=new Button(this);
        styleButton(back,R.string.review_return);
        back.setText(R.string.review_return);
        back.setTag("review-return");
        back.setOnClickListener(v->openReviewIndex(filter,marked,query,order.issuesFirst));
        LinearLayout card=(LinearLayout)controlCards[index];
        reviewSteps=new LinearLayout(this);
        reviewSteps.setOrientation(LinearLayout.HORIZONTAL);
        Button previous=reviewStep(R.string.review_previous,"review-previous");
        Button next=reviewStep(R.string.review_next,"review-next");
        reviewPosition=new TextView(this);
        reviewPosition.setTag("review-position");reviewPosition.setTextColor(INK);
        reviewPosition.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        card.addView(reviewPosition,verticalParams(4,0));
        card.addView(reviewSteps,verticalParams(4,0));
        card.addView(back,verticalParams(4,4));
        // Titles and the query stay fixed while answers, visibility and marks change.
        boolean[] titleMatches=new boolean[controls.length];
        java.util.function.BiPredicate<Integer,String> subset=ReviewIndex.search(query);
        for(int i=0;i<controls.length;i++)titleMatches[i]=subset.test(i+1,controls[i]);
        java.util.function.Supplier<ReviewIndex.Cursor> cursor=()->new ReviewIndex.Cursor(order,index,i->{
            if(!titleMatches[i]||controlCards[i].getVisibility()!=View.VISIBLE)return false;
            boolean checked=reviewMarks[i].isChecked();
            return (!marked||checked)&&ReviewIndex.includes(filter,Math.max(0,statuses[i].getSelectedItemPosition()),
                ReviewIndex.hasNote(evidence[i].getText()),checked);
        });
        java.util.function.IntConsumer visit=target->{
            if(target==index)jumpToControl(index);
            else if(target>=0)selectReviewResult(target,filter,marked,query,order);
        };
        previous.setOnClickListener(v->visit.accept(cursor.get().previous));
        next.setOnClickListener(v->visit.accept(cursor.get().next));
        resumeReview.setOnClickListener(v->visit.accept(cursor.get().resume));
        refreshReviewSteps=()->{
            ReviewIndex.Cursor live=cursor.get();
            previous.setEnabled(live.previous>=0);
            next.setEnabled(live.next>=0);
            reviewSteps.setVisibility(previous.isEnabled()||next.isEnabled()?View.VISIBLE:View.GONE);
            String position=live.position>0?getString(R.string.review_position,live.position,live.total)
                :live.total==0?t(R.string.review_empty):getString(R.string.review_outside,live.total);
            if(!position.contentEquals(reviewPosition.getText()))reviewPosition.setText(position);
            reviewBookmark=live.resume<0?null:new ReviewBookmark(live.resume,filter,marked,order.issuesFirst);
            resumeReview.setVisibility(live.resume<0?View.GONE:View.VISIBLE);
            if(live.resume>=0){
                String label=t(R.string.review_resume)+" · "+(live.resume+1)+". "+controls[live.resume];
                if(!label.contentEquals(resumeReview.getText()))resumeReview.setText(label);
            }
        };
        refreshReviewSteps.run();
        reviewReturn=back;
        if(!scroll)return;
        // Wait for the previous card to shrink before measuring the selected card.
        pageRoot.addOnLayoutChangeListener(new View.OnLayoutChangeListener(){
            @Override public void onLayoutChange(View view,int l,int t,int r,int b,int ol,int ot,int or,int ob){
                view.removeOnLayoutChangeListener(this);
                if(reviewReturn==back)jumpToControl(index);
            }
        });
    }
    private String reviewStatus(int state,boolean noted,boolean marked,String[] names){
        String status=stateLabels[state];
        if(marked)status+=" · "+names[ReviewIndex.MARKED];
        if(ReviewIndex.includes(ReviewIndex.DRAFT,state,noted))status+=" · "+names[ReviewIndex.DRAFT];
        if(ReviewIndex.includes(ReviewIndex.MISSING,state,noted))status+=" · "+names[ReviewIndex.MISSING];
        if(ReviewIndex.includes(ReviewIndex.REASON,state,noted))status+=" · "+names[ReviewIndex.REASON];
        return status;
    }
    private String priorityRow(int i,String[] names){
        int state=Math.max(0,statuses[i].getSelectedItemPosition());
        return (i+1)+". "+controls[i]+"\n"+reviewStatus(state,ReviewIndex.hasNote(evidence[i].getText()),
            reviewMarks[i].isChecked(),names);
    }
    private String worksheetPriorities(int sector){
        String[] names=getResources().getStringArray(R.array.review_filters);
        StringBuilder text=new StringBuilder(t(R.string.worksheet_priorities));
        for(int i:CompanyProfile.priorities(sector))text.append("\n\n").append(priorityRow(i,names));
        return text.toString();
    }
    private void updatePriorityLinks(){
        if(profileLinks==null||profileLinks.getChildCount()==0)return;
        String[] names=getResources().getStringArray(R.array.review_filters);
        for(int n=0;n<profileLinks.getChildCount();n++){
            Button link=(Button)profileLinks.getChildAt(n);
            int i=(Integer)link.getTag();
            String text=(n==0?sectorQuestions[i].getText()+"\n":"")+"↓  "+priorityRow(i,names);
            if(!text.contentEquals(link.getText()))link.setText(text);
        }
    }
    private void openReviewIndex(int initialFilter){
        openReviewIndex(initialFilter==ReviewIndex.MARKED?ReviewIndex.ALL:initialFilter,initialFilter==ReviewIndex.MARKED,"",initialFilter==ReviewIndex.FOLLOW_UP);
    }
    private void openReviewIndex(int initialFilter,boolean initialMarked,String initialQuery,boolean initialIssuesFirst){
        ScrollView scroll=new ScrollView(this);
        LinearLayout panel=new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(16),dp(4),dp(16),dp(8));
        panel.setBackgroundColor(WHITE);
        scroll.addView(panel);
        EditText search=new EditText(this);
        styleField(search);search.setSingleLine(true);search.setHint(t(R.string.review_search)+" · 1, 4-6");
        search.setTag("review-search");search.setSaveEnabled(false);
        search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        search.setText(initialQuery);
        search.setSelection(search.length());
        panel.addView(search);
        Spinner filter=new Spinner(this);styleSpinner(filter);filter.setTag("review-filter");
        panel.addView(filter);
        CheckBox markedOnly=new CheckBox(this);
        markedOnly.setTag("review-marked-only");markedOnly.setMinimumHeight(dp(48));
        markedOnly.setTextColor(INK);markedOnly.setChecked(initialMarked);
        panel.addView(markedOnly);
        CheckBox issuesFirst=new CheckBox(this);
        issuesFirst.setTag("review-issues-first");issuesFirst.setMinimumHeight(dp(48));
        issuesFirst.setTextColor(INK);issuesFirst.setText(R.string.review_issues_first);
        issuesFirst.setChecked(initialIssuesFirst);panel.addView(issuesFirst);
        TextView count=new TextView(this);infoPanel(count);
        count.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        panel.addView(count);
        Button batch=new Button(this),undoBatch=new Button(this);
        styleButton(batch,R.string.review_batch);batch.setTag("review-batch");
        styleButton(undoBatch,R.string.review_undo);undoBatch.setTag("review-undo");
        panel.addView(batch,verticalParams(2,2));
        Button unmark=new Button(this);
        styleButton(unmark,R.string.review_unmark);unmark.setTag("review-unmark");
        panel.addView(unmark,verticalParams(2,2));
        panel.addView(undoBatch,verticalParams(2,2));
        Button redoBatch=new Button(this);
        styleButton(redoBatch,R.string.review_redo);redoBatch.setTag("review-redo");
        panel.addView(redoBatch,verticalParams(2,2));
        ReviewIndex.MarkHistory history=new ReviewIndex.MarkHistory();
        java.util.BitSet additions=new java.util.BitSet(),removals=new java.util.BitSet();
        LinearLayout rows=new LinearLayout(this);rows.setOrientation(LinearLayout.VERTICAL);
        rows.setTag("review-rows");panel.addView(rows);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(R.string.review_index)
            .setView(scroll).setNeutralButton(R.string.review_clear,null)
            .setNegativeButton(android.R.string.cancel,null).create();
        String[] names=getResources().getStringArray(R.array.review_filters);
        ReviewIndex.Counts totals=new ReviewIndex.Counts();
        int[] states=new int[controls.length];
        boolean[] noted=new boolean[controls.length],marked=new boolean[controls.length];
        boolean[] visible=new boolean[controls.length],matching=new boolean[controls.length];
        for(int i=0;i<controls.length;i++){
            visible[i]=controlCards[i].getVisibility()==View.VISIBLE;
            states[i]=Math.max(0,statuses[i].getSelectedItemPosition());
            noted[i]=ReviewIndex.hasNote(evidence[i].getText());
            marked[i]=reviewMarks[i].isChecked();
        }

        Runnable updateFilters=()->{
            int previous=Math.max(0,filter.getSelectedItemPosition());
            java.util.function.BiPredicate<Integer,String> subset=ReviewIndex.search(search.getText().toString());
            ReviewIndex.Counts matches=new ReviewIndex.Counts();
            totals.clear();
            for(int i=0;i<controls.length;i++){
                if(visible[i])totals.add(states[i],noted[i],marked[i]);
                matching[i]=visible[i]&&subset.test(i+1,controls[i]);
                if(matching[i])matches.add(states[i],noted[i],marked[i]);
            }
            markedOnly.setVisibility(markedOnly.isChecked()||totals.all[ReviewIndex.MARKED]>0?View.VISIBLE:View.GONE);
            markedOnly.setText(names[ReviewIndex.MARKED]+" ("+matches.all[ReviewIndex.MARKED]+")");
            String[] labels=new String[ReviewIndex.MARKED];
            for(int f=0;f<labels.length;f++)labels[f]=names[f]+" ("+matches.count(f,markedOnly.isChecked())+")";
            filter.setAdapter(styledChoices(labels));
            filter.setSelection(previous);
        };
        updateFilters.run();
        filter.setSelection(initialFilter);
        Runnable render=()->{
            rows.removeAllViews();
            additions.clear();removals.clear();
            int selected=Math.max(0,filter.getSelectedItemPosition());
            String query=search.getText().toString();
            ReviewIndex.Order order=new ReviewIndex.Order(states,issuesFirst.isChecked());
            for(int i:order.rows){
                if(!matching[i]||(markedOnly.isChecked()&&!marked[i])
                        ||!ReviewIndex.includes(selected,states[i],noted[i],marked[i]))continue;
                if(!marked[i])additions.set(i);
                else if(markedOnly.isChecked())removals.set(i);
                int index=i;
                Button link=new Button(this);styleButton(link,R.string.review_index);
                link.setGravity(android.view.Gravity.START|android.view.Gravity.CENTER_VERTICAL);
                String status=reviewStatus(states[i],noted[i],marked[i],names);
                link.setText((i+1)+". "+controls[i]+"\n"+status);
                link.setOnClickListener(v->{
                    dialog.dismiss();
                    selectReviewResult(index,selected,markedOnly.isChecked(),query,order);
                });
                rows.addView(link,verticalParams(2,2));
            }
            batch.setVisibility(additions.isEmpty()?View.GONE:View.VISIBLE);
            batch.setText(getString(R.string.review_batch,additions.cardinality())+"\n"+ReviewIndex.MarkHistory.numbers(additions));
            unmark.setVisibility(removals.isEmpty()?View.GONE:View.VISIBLE);
            unmark.setText(getString(R.string.review_unmark,removals.cardinality())+"\n"+ReviewIndex.MarkHistory.numbers(removals));
            undoBatch.setVisibility(history.lastSize()==0?View.GONE:View.VISIBLE);
            undoBatch.setText(getString(history.undoRemoval()?R.string.review_undo_unmark:R.string.review_undo,history.lastSize())+"\n"+history.undoNumbers());
            redoBatch.setVisibility(history.redoSize()==0?View.GONE:View.VISIBLE);
            redoBatch.setText(getString(history.redoRemoval()?R.string.review_redo_unmark:R.string.review_redo,history.redoSize())+"\n"+history.redoNumbers());
            count.setText(rows.getChildCount()==0?t(R.string.review_empty):
                getString(R.string.review_matches,rows.getChildCount(),totals.count(selected,markedOnly.isChecked())));
        };
        Runnable syncMarks=()->{
            for(int i=0;i<marked.length;i++)reviewMarks[i].setChecked(marked[i]);
            refreshProfile();
            // Removing the only mark can hide a control. Undo must be able to bring it back.
            for(int i=0;i<visible.length;i++)visible[i]=controlCards[i].getVisibility()==View.VISIBLE;
            updateFilters.run();
            render.run();
        };
        batch.setOnClickListener(v->{history.apply(additions,marked);syncMarks.run();});
        unmark.setOnClickListener(v->{history.remove(removals,marked);syncMarks.run();});
        undoBatch.setOnClickListener(v->{history.undo(marked);syncMarks.run();});
        redoBatch.setOnClickListener(v->{history.redo(marked);syncMarks.run();});
        issuesFirst.setOnCheckedChangeListener((v,on)->render.run());
        markedOnly.setOnCheckedChangeListener((v,on)->{updateFilters.run();render.run();});
        filter.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onItemSelected(AdapterView<?> p,View v,int pos,long id){render.run();}
            public void onNothingSelected(AdapterView<?> p){}
        });
        search.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){updateFilters.run();render.run();}
            public void afterTextChanged(android.text.Editable s){}
        });
        render.run();
        dialog.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN
            |android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        showWorksheetDialog(dialog);
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->{
            clearReviewReturn();
            issuesFirst.setChecked(false);
            markedOnly.setChecked(false);
            filter.setSelection(ReviewIndex.ALL);
            search.setText("");
            scroll.scrollTo(0,0);
        });
    }
    private void refreshPending(){
        if(nextReview==null||controlCards==null||controlCards[controlCards.length-1]==null)return;
        int count=0,followUp=0;
        nextReviewIndex=-1;
        for(int i=0;i<controlCards.length;i++){
            if(controlCards[i].getVisibility()!=View.VISIBLE)continue;
            int state=statuses[i].getSelectedItemPosition();
            if(ReviewIndex.includes(ReviewIndex.FOLLOW_UP,state,ReviewIndex.hasNote(evidence[i].getText()),
                    reviewMarks[i].isChecked()))followUp++;
            if(state>0)continue;
            if(nextReviewIndex<0)nextReviewIndex=i;
            count++;
        }
        updateReviewShortcut(followUpReview,ReviewIndex.FOLLOW_UP,followUp);
        nextReview.setEnabled(count>0);
        nextReview.setText(getString(R.string.review_pending,count));
    }
    private View[] assetCards,controlCards;
    private Spinner profileChoice(int title,int values){
        label(t(title),16);
        Spinner field=new Spinner(this);
        field.setContentDescription(t(title));
        field.setAdapter(styledChoices(getResources().getStringArray(values)));
        styleSpinner(field);content.addView(field);
        field.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onItemSelected(AdapterView<?> parent,View view,int position,long id){refreshProfile();}
            public void onNothingSelected(AdapterView<?> parent){}
        });
        return field;
    }
    private void profileFields(){
        sizeChoice=profileChoice(R.string.profile_size,R.array.company_sizes);
        sectorChoice=profileChoice(R.string.profile_sector,R.array.company_sectors);
        button(R.string.profile_activities,v->chooseActivities());
        showEverything=new CheckBox(this);
        showEverything.setTag("company-full");showEverything.setText(R.string.profile_full);
        showEverything.setMinimumHeight(dp(48));showEverything.setTextColor(INK);
        showEverything.setOnCheckedChangeListener((v,on)->refreshProfile());
        content.addView(showEverything);
        profileCount=new TextView(this);infoPanel(profileCount);content.addView(profileCount);
        profileLinks=new LinearLayout(this);profileLinks.setOrientation(LinearLayout.VERTICAL);
        profileLinks.setTag("priority-links");
        content.addView(profileLinks);
        resumeReview=button(R.string.review_resume,null);
        resumeReview.setTag("review-resume");resumeReview.setVisibility(View.GONE);
        nextReview=button(R.string.review_pending,v->jumpToControl(nextReviewIndex));
        button(R.string.review_index,v->openReviewIndex(ReviewIndex.ALL));
        markedReview=button(R.string.review_marked_count,v->openReviewIndex(ReviewIndex.MARKED));
        markedReview.setTag("review-marked-list");
        markedReview.setVisibility(View.GONE);
        profileCount.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
    }
    private int sizeIndex(){return Math.max(0,sizeChoice.getSelectedItemPosition());}
    private int sectorIndex(){return Math.max(0,sectorChoice.getSelectedItemPosition());}
    private boolean[] visibleRows(boolean[] scope,Spinner[] answers,EditText[] notes,CheckBox[] marks){
        boolean[] rows=new boolean[answers.length];
        for(int i=0;i<rows.length;i++){
            rows[i]=i>=scope.length||scope[i]||answers[i].getSelectedItemPosition()>0
                ||notes[i].length()>0||(marks!=null&&marks[i].isChecked());
        }
        return rows;
    }
    private final class ProfileRows {
        final boolean[] inventory,checks;
        ProfileRows(int size,int sector){
            CompanyProfile plan=new CompanyProfile(size,sector,showEverything.isChecked(),extras);
            inventory=visibleRows(plan.assets,assetStates,assetNotes,null);
            checks=visibleRows(plan.controls,statuses,evidence,reviewMarks);
        }
        private int count(boolean[] rows){
            int n=0;
            for(boolean visible:rows)if(visible)n++;
            return n;
        }
        String summary(){
            return getString(R.string.profile_count,count(inventory),count(checks));
        }
    }
    private int appendChanges(StringBuilder out,int heading,View[] cards,boolean[] proposed,String[] names,
                               boolean showing,boolean numbered){
        int count=0;
        for(int i=0;i<cards.length;i++){
            boolean visible=cards[i].getVisibility()==View.VISIBLE;
            if(proposed[i]!=showing||visible==showing)continue;
            if(count++==0)out.append("\n").append(t(heading));
            out.append("\n• ");
            if(numbered)out.append(i+1).append(". ");
            out.append(names[i]);
        }
        return count;
    }
    private String profileImpact(int size,int sector){
        ProfileRows rows=new ProfileRows(size,sector);
        StringBuilder impact=new StringBuilder(rows.summary());
        StringBuilder details=new StringBuilder();
        for(boolean showing:new boolean[]{true,false}){
            StringBuilder group=new StringBuilder();
            int count=appendChanges(group,R.string.enterprise_inventory,assetCards,rows.inventory,assetCategories,showing,false);
            count+=appendChanges(group,R.string.checklist,controlCards,rows.checks,controls,showing,true);
            String heading=t(showing?R.string.demo_show:R.string.demo_hide);
            impact.append("\n").append(heading).append(" · ").append(java.text.NumberFormat.getIntegerInstance(
                getResources().getConfiguration().getLocales().get(0)).format(count));
            if(count>0)details.append("\n\n").append(heading).append(group);
        }
        if(details.length()==0)details.append("\n").append(t(R.string.demo_unchanged));
        return impact.append(details).toString();
    }
    private void filterCards(View[] cards,boolean[] rows){
        for(int i=0;i<cards.length;i++)cards[i].setVisibility(rows[i]?View.VISIBLE:View.GONE);
    }
    private void refreshProfile(){
        if(profileCount==null||controlCards==null||controlCards[controlCards.length-1]==null||evidence[evidence.length-1]==null)return;
        int size=sizeIndex(),sector=sectorIndex();
        boolean tailored=size!=0||sector!=0||!extras.isEmpty();
        showEverything.setVisibility(!tailored?View.GONE:View.VISIBLE);
        ProfileRows rows=new ProfileRows(size,sector);
        filterCards(assetCards,rows.inventory);
        filterCards(controlCards,rows.checks);
        int markedCount=0;
        for(CheckBox mark:reviewMarks)if(mark.isChecked())markedCount++;
        markedReview.setText(getString(R.string.review_marked_count,markedCount));
        markedReview.setVisibility(markedCount==0?View.GONE:View.VISIBLE);
        if(refreshReviewSteps!=null)refreshReviewSteps.run();
        profileCount.setText((extras.isEmpty()?"":activitySummary()+"\n")+rows.summary());
        refreshPending();
        profileLinks.removeAllViews();
        int focus=CompanyProfile.priorities(sector)[0];
        String prompt=getResources().getStringArray(R.array.sector_questions)[sector];
        for(TextView question:sectorQuestions)question.setVisibility(View.GONE);
        sectorQuestions[focus].setText(prompt);
        sectorQuestions[focus].setVisibility(View.VISIBLE);
        if(tailored)for(int index:CompanyProfile.priorities(sector)){
            Button link=new Button(this);
            link.setTag(index);
            link.setAllCaps(false);link.setMinimumHeight(dp(48));link.setTextColor(NAVY);
            link.setBackground(surface(0xffe6f4f3,LINE,8));
            link.setOnClickListener(v->jumpToControl(index));
            profileLinks.addView(link,verticalParams(3,3));
        }
        updatePriorityLinks();
    }
    private Button followUpReview,missingNotes,missingReasons,reviewIssues,incompleteReview;
    private void updateReviewShortcut(Button shortcut,int filter,int count){
        if(shortcut==null)return; // The read-only demo shares the summary.
        shortcut.setVisibility(count==0?View.GONE:View.VISIBLE);
        if(count>0){
            String name=getResources().getStringArray(R.array.review_filters)[filter];
            shortcut.setText(name+" ("+count+")");
        }
    }
    private void updateSummary(){
        updatePriorityLinks();
        refreshPending();
        int[] counts=new int[stateLabels.length];
        int documented=0,missing=0,reasons=0,issues=0,incomplete=0;
        for(int i=0;i<statuses.length;i++){
            int state=statuses[i].getSelectedItemPosition();
            if(state>=0&&state<counts.length)counts[state]++;
            boolean noted=ReviewIndex.hasNote(evidence[i].getText());
            if(ReviewIndex.includes(ReviewIndex.INCOMPLETE,state,noted))incomplete++;
            if(ReviewIndex.includes(ReviewIndex.ISSUES,state,noted))issues++;
            if(ReviewIndex.includes(ReviewIndex.MISSING,state,noted))missing++;
            if(ReviewIndex.includes(ReviewIndex.REASON,state,noted))reasons++;
            if(state>=1&&state<=3&&noted)documented++;
        }
        updateReviewShortcut(incompleteReview,ReviewIndex.INCOMPLETE,incomplete);
        updateReviewShortcut(reviewIssues,ReviewIndex.ISSUES,issues);
        if(refreshReviewSteps!=null)refreshReviewSteps.run();
        updateReviewShortcut(missingNotes,ReviewIndex.MISSING,missing);
        updateReviewShortcut(missingReasons,ReviewIndex.REASON,reasons);
        StringBuilder text=new StringBuilder();for(int i=0;i<counts.length;i++){if(i>0)text.append("  |  ");text.append(stateLabels[i]).append(": ").append(counts[i]);}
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
    private void invalidateHttps(){
        revision++;httpsCriteria=null;httpsCompany="";httpsScope="";observation="";
        if(result!=null)result.setText(R.string.not_checked);
    }
    private String technicalText(){
        if(!validScope()||!permission.isChecked()||httpsCriteria==null||!httpsCompany.equals(company.getText().toString())||!httpsScope.equals(scope.getText().toString()))
            return t(R.string.tech_missing);
        HttpsCriteria r=httpsCriteria;
        StringBuilder out=new StringBuilder(t(R.string.tech_notice)).append("\n\n").append(r.host).append(" | UTC: ").append(r.utc)
            .append("\nHTTP ").append(r.status).append("\n").append(t(R.string.https_observed)).append("\n\n");
        int[] criteria={R.string.tech_hsts,R.string.tech_nosniff,R.string.tech_frame};
        for(int i=0;i<r.outcomes.length;i++){
            int state=r.outcomes[i];
            out.append(HttpsCriteria.HEADERS[i]).append("\n").append(t(criteria[i])).append("\n")
                .append(t(state==HttpsCriteria.MATCH?R.string.tech_match:state==HttpsCriteria.REVIEW?R.string.tech_review:R.string.tech_unknown)).append("\n\n");
        }
        return out.toString();
    }
    private void showTechnical(){info(R.string.tech_title,technicalText());}
    private void checkDomain(){checkDomain(null);}
    private void checkDomain(Runnable next){
        if(!permission.isChecked()){result.setText(R.string.need_permission);return;}
        final String host;
        try{
            host=IDN.toASCII(domain.getText().toString().trim(),IDN.USE_STD3_ASCII_RULES).toLowerCase(Locale.ROOT);
            if(host.length()>253||!host.matches("[a-z0-9](?:[a-z0-9-]*[a-z0-9])?(?:\\.[a-z0-9](?:[a-z0-9-]*[a-z0-9])?)+")||host.matches("[0-9.]+"))throw new IllegalArgumentException();
            for(String part:host.split("\\."))if(part.length()>63)throw new IllegalArgumentException();
        }catch(Exception e){result.setText(R.string.invalid_domain);return;}
        final int requestRevision=revision,requestScope=scopeRevision;final String requestCompany=company.getText().toString(),requestScopeText=scope.getText().toString();
        final boolean scoped=validScope();check.setEnabled(false);httpsCriteria=null;observation="";result.setText(R.string.running);
        executor.execute(()->{
            HttpsURLConnection c=null;String report;HttpsCriteria assessed=null;
            try{
                c=(HttpsURLConnection)new URL("https://"+host+"/").openConnection();c.setInstanceFollowRedirects(false);c.setConnectTimeout(8000);c.setReadTimeout(8000);c.setRequestMethod("HEAD");c.setUseCaches(false);
                int code=c.getResponseCode();assessed=new HttpsCriteria(host,java.time.Instant.now().toString(),code,c.getHeaderFields());StringBuilder out=new StringBuilder(host).append("\n").append(t(R.string.https_observed)).append("\nHTTP ").append(code).append("\n");
                for(String header:new String[]{"Strict-Transport-Security","Content-Security-Policy","X-Content-Type-Options","Referrer-Policy","Permissions-Policy","X-Frame-Options"}){
                    String value=c.getHeaderField(header);out.append(header).append(": ").append(t(value==null||value.trim().isEmpty()?R.string.absent:R.string.present)).append("\n");
                }
                report=out.append(t(R.string.observation_limit)).toString();
            }catch(Exception e){report=host+"\n"+t(R.string.failed);}finally{if(c!=null)c.disconnect();}
            final String output=report;final HttpsCriteria measured=assessed;runOnUiThread(()->{if(!isFinishing()&&!isDestroyed()){if(requestRevision==revision&&requestScope==scopeRevision&&permission.isChecked()){observation=output;result.setText(output);if(scoped&&sameScope(requestCompany,requestScopeText)){httpsCriteria=measured;httpsCompany=requestCompany;httpsScope=requestScopeText;}}else result.setText(R.string.not_checked);check.setEnabled(true);if(next!=null)next.run();}});
        });
    }
    private void previewReport(){
        String report=reportText();
        if(report.length()>AuditPdf.MAX_CHARS){info(R.string.report_preview,t(R.string.pdf_error));return;}
        showSearchDialog(new AlertDialog.Builder(this).setTitle((demo()?"DEMO · ":"")+t(R.string.report_preview))
            .setPositiveButton(android.R.string.ok,null),report,R.string.report_search);
    }
    private AlertDialog showSearchDialog(AlertDialog.Builder builder,String report,int hint){
        TextView body=new TextView(this);
        infoPanel(body);body.setTextIsSelectable(true);body.setSaveEnabled(false);
        body.setTag("report-preview-text");body.setText(report,TextView.BufferType.SPANNABLE);
        android.text.Spannable text=(android.text.Spannable)body.getText();
        ScrollView scroll=new ScrollView(this);scroll.addView(body);
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(12),0,dp(12),0);
        EditText search=new EditText(this);styleField(search);search.setSingleLine(true);
        search.setTag("report-search");search.setHint(hint);
        search.setSaveEnabled(false);search.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        search.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE
            |android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        panel.addView(search);
        LinearLayout nav=new LinearLayout(this);
        Button prev=new Button(this),next=new Button(this);
        styleButton(prev,R.string.review_previous);prev.setText(R.string.review_previous);prev.setTag("report-prev");
        styleButton(next,R.string.review_next);next.setText(R.string.review_next);next.setTag("report-next");
        TextView count=new TextView(this);count.setTextColor(INK);count.setTag("report-count");
        count.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        count.setGravity(android.view.Gravity.CENTER);nav.setGravity(android.view.Gravity.CENTER_VERTICAL);
        nav.addView(prev,new LinearLayout.LayoutParams(0,-2,1));
        nav.addView(count,new LinearLayout.LayoutParams(0,-2,1));
        nav.addView(next,new LinearLayout.LayoutParams(0,-2,1));
        panel.addView(nav,verticalParams(2,2));
        panel.addView(scroll,new LinearLayout.LayoutParams(-1,-2,1));
        ReportSearch matches=new ReportSearch(report);
        android.text.style.BackgroundColorSpan highlight=new android.text.style.BackgroundColorSpan(0xffffd66b);
        Runnable reveal=()->{
            android.text.Layout layout=body.getLayout();
            int y=matches.start()<0||layout==null?0:layout.getLineTop(layout.getLineForOffset(matches.start()));
            scroll.scrollTo(0,Math.max(0,y-scroll.getHeight()/4));
        };
        Runnable render=()->{
            text.removeSpan(highlight);
            if(matches.count()>0)text.setSpan(highlight,matches.start(),matches.end(),android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            nav.setVisibility(search.length()==0?View.GONE:View.VISIBLE);
            count.setText(getString(R.string.review_matches,matches.current(),matches.count()));
            prev.setEnabled(matches.current()>1);next.setEnabled(matches.current()<matches.count());
            body.removeCallbacks(reveal);body.post(reveal);
        };
        prev.setOnClickListener(v->{matches.move(-1);render.run();});
        next.setOnClickListener(v->{matches.move(1);render.run();});
        search.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){matches.find(s.toString());render.run();}
            public void afterTextChanged(android.text.Editable s){}
        });
        nav.setVisibility(View.GONE);
        AlertDialog dialog=builder.setView(panel).create();
        dialog.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN
            |android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        showWorksheetDialog(dialog);
        return dialog;
    }
    private void appendFollowUp(StringBuilder report){
        int[] states=new int[controls.length];
        boolean[] noted=new boolean[controls.length];
        for(int i=0;i<states.length;i++){
            states[i]=statuses[i].getSelectedItemPosition();
            noted[i]=ReviewIndex.hasNote(evidence[i].getText());
        }
        String rows=ReviewIndex.followUp(states,noted,stateLabels,getResources().getStringArray(R.array.review_filters));
        if(!rows.isEmpty())report.append(t(R.string.report_followup)).append("\n").append(rows).append("\n");
    }
    private String reportText(){
        updateSummary();StringBuilder r=new StringBuilder(demo()?t(R.string.demo_banner):t(R.string.app_name)).append("\n").append(t(R.string.company)).append(": ").append(company.getText()).append("\n").append(t(R.string.domain)).append(": ").append(domain.getText()).append("\n").append(summary.getText()).append("\n\n");
        appendFollowUp(r);
        if(!demo()&&sizeChoice!=null){
            r.append(t(R.string.profile_size)).append(": ").append(sizeChoice.getSelectedItem()).append("\n")
                .append(t(R.string.profile_sector)).append(": ").append(sectorChoice.getSelectedItem().toString().split(" · ",2)[0]).append("\n");
            if(!extras.isEmpty())r.append(t(R.string.profile_activities)).append(": ").append(activitySummary()).append("\n");
            r.append("\n");
        }
        r.append(t(R.string.enterprise_inventory)).append("\n").append(t(R.string.enterprise_scope)).append(": ").append(scope.getText()).append("\n").append(t(R.string.enterprise_authorization)).append(": ").append(demo()?t(R.string.demo_banner):scopeAuthorized.isChecked()?t(R.string.authorization_yes):t(R.string.authorization_no)).append("\n");
        for(int i=0;i<assetCategories.length;i++)r.append(assetCategories[i]).append(": ").append(assetStates[i].getSelectedItem()).append("\n").append(assetNotes[i].getText()).append("\n");
        r.append("\n").append(t(R.string.evidence_notice)).append("\n");
        for(int i=0;i<controls.length;i++)r.append(i+1).append(". ").append(controls[i]).append(": ").append(statuses[i].getSelectedItem()).append("\n").append(evidence[i].getText()).append("\n\n");
        if(validScope())r.append("\n").append(t(R.string.risk_title)).append("\n").append(dashboardText()).append("\n");
        appendRecords(r);appendEvidence(r);appendCorrelation(r);appendPriorities(r);appendAutoAudit(r);
        if(historyMatchesCurrent()&&!autoAuditCurrent(autoAuditLast))try{r.append("\n\n").append(t(R.string.history_title)).append("\n").append(historicalText());}catch(Exception e){r.append("\n").append(t(R.string.history_error));}
        r.append(!demo()&&(observation.isEmpty()||!permission.isChecked())?t(R.string.not_checked):observation);
        if(validScope()&&permission.isChecked()&&httpsCriteria!=null)r.append("\n\n").append(t(R.string.tech_title)).append("\n").append(technicalText());
        appendGuidance(r);r.append("\n\n").append(t(R.string.disclaimer));
        return r.toString();
    }
    private void share(){
        final String report=reportText();
        new AlertDialog.Builder(this).setMessage(R.string.share_warning).setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.share,(d,w)->{
            Intent i=new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,report);startActivity(Intent.createChooser(i,t(R.string.share)));
        }).show();
    }
    private static final int CREATE_PDF=411;
    private final ExecutorService pdfExecutor=Executors.newSingleThreadExecutor();
    private byte[] pendingPdf;
    private boolean pdfBusy=false;
    private int pdfRevision;
    private void exportPdf(){
        if(pdfBusy||pendingPdf!=null)return;
        if(!validScope()){info(R.string.pdf_title,t(R.string.import_auth));return;}
        new AlertDialog.Builder(this).setTitle(R.string.pdf_title).setMessage(R.string.pdf_warning)
            .setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.pdf_title,(d,w)->{
                if(!validScope()||pdfBusy)return;
                String report="UTC: "+java.time.Instant.now()+"\n\n"+reportText(),title=demo()?"DEMO · ITSECQ":t(R.string.pdf_report),chartTitle=t(R.string.risk_confirmed);
                String[] labels=hasScopedFindings()?severityLabels.clone():new String[0];
                int[] counts=hasScopedFindings()?activePriorities():new int[0];
                renderPdfReport(report,title,chartTitle,labels,counts,demo()?"ITSECQ-DEMO":"ITSECQ");
            }).show();
    }
    private void renderPdfReport(String report,String title,String chartTitle,String[] labels,int[] counts,String prefix){
        if(!alive()||pdfBusy||pendingPdf!=null||!validScope())return;
        if(report.length()>AuditPdf.MAX_CHARS){info(R.string.pdf_title,t(R.string.pdf_error));return;}
        final boolean rtl=getResources().getConfiguration().getLayoutDirection()==View.LAYOUT_DIRECTION_RTL;
        final int fg=collectorForegroundRevision;
        pdfRevision=scopeRevision;pdfBusy=true;
        Toast.makeText(this,R.string.running,Toast.LENGTH_SHORT).show();
        pdfExecutor.execute(()->{
            try{
                android.graphics.Bitmap logo=android.graphics.BitmapFactory.decodeResource(getResources(),R.drawable.itsecq_logo);
                byte[] bytes;
                try{bytes=AuditPdf.render(logo,title,chartTitle,report,labels,counts,rtl);}finally{if(logo!=null)logo.recycle();}
                runOnUiThread(()->{
                    if(!alive())return;pdfBusy=false;
                    if(pdfRevision!=scopeRevision||fg!=collectorForegroundRevision||!guidanceForeground||!validScope())return;
                    pendingPdf=bytes;
                    try{
                        Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                            .setType("application/pdf").putExtra(Intent.EXTRA_TITLE,prefix+"-"+java.time.LocalDate.now()+".pdf");
                        startActivityForResult(intent,CREATE_PDF);
                    }catch(Exception e){pendingPdf=null;info(R.string.pdf_title,t(R.string.pdf_error));}
                });
            }catch(Exception e){runOnUiThread(()->{if(alive()){pdfBusy=false;info(R.string.pdf_title,t(R.string.pdf_error));}});}
        });
    }
    private void pdfDestination(int resultCode,Intent data){
        byte[] bytes=pendingPdf;pendingPdf=null;
        if(resultCode!=RESULT_OK)return;
        if(bytes==null||data==null||data.getData()==null||pdfRevision!=scopeRevision||!validScope()){
            info(R.string.pdf_title,t(R.string.pdf_error));return;
        }
        Uri uri=data.getData();pdfBusy=true;
        pdfExecutor.execute(()->{
            boolean ok=false;
            try(java.io.OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
                if(out==null)throw new java.io.IOException();out.write(bytes);out.flush();ok=true;
            }catch(Exception e){ok=false;}
            final boolean saved=ok;runOnUiThread(()->{if(alive()){pdfBusy=false;info(R.string.pdf_title,t(saved?R.string.pdf_saved:R.string.pdf_error));}});
        });
    }
    @Override protected void onStart(){super.onStart();if(demo())return;publicRefresh.start();observeFeedNetwork();refreshFeeds(false);}
    @Override protected void onStop(){publicRefresh.stop();stopObservingFeedNetwork();super.onStop();}
    @Override protected void onResume(){super.onResume();guidanceForeground=true;updateGuidanceConnectivity();}
    @Override protected void onPause(){collectorForegroundRevision++;guidanceForeground=false;if(autoAuditActive!=null)autoAuditActive.requestStop();if(guidance!=null){guidance.paused=true;renderGuidance();}if(serviceDiscovery!=null)serviceDiscovery.stop(true);super.onPause();}
    @Override protected void onDestroy(){feedExecutor.shutdownNow();if(autoAuditActive!=null)autoAuditActive.requestStop();autoAuditExecutor.shutdownNow();if(serviceDiscovery!=null)serviceDiscovery.stop(true);executor.shutdownNow();evidenceExecutor.shutdownNow();localAiExecutor.shutdownNow();if(ai!=null)ai.cancelSignIn();aiExecutor.shutdownNow();vaultExecutor.shutdown();osvExecutor.shutdownNow();nvdExecutor.shutdownNow();pdfExecutor.shutdownNow();pendingPdf=null;pendingPortable=null;super.onDestroy();}
}
