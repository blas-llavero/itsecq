// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

import android.content.Context;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.os.Handler;
import android.os.Looper;
import java.util.*;

/** One bounded DNS-SD browse on the explicitly selected active network; no resolution or probing. */
@android.annotation.TargetApi(33)
final class ServiceDiscovery {
    static final String[] TYPES={"_ipp._tcp","_ipps._tcp","_http._tcp","_https._tcp","_smb._tcp","_workstation._tcp"};
    static final int LIMIT=50;
    interface Completion {void done(List<String> names,boolean partial,boolean error);}
    private final NsdManager manager;
    private final NetworkInventory.Snapshot network;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final String type;
    private final Completion completion;
    private final Set<String> names=new LinkedHashSet<>();
    private boolean started,stopping,finished,cancelled,partial;
    private final Runnable timeout=()->stop(false);
    private final NsdManager.DiscoveryListener listener=new NsdManager.DiscoveryListener(){
        public void onDiscoveryStarted(String t){started=true;if(stopping)requestStop();}
        public void onStartDiscoveryFailed(String t,int e){finish(true);}
        public void onDiscoveryStopped(String t){finish(false);}
        public void onStopDiscoveryFailed(String t,int e){
            // One bounded retry. Keep results unusable if the framework cannot confirm stop.
            if(!retry){retry=true;handler.postDelayed(()->requestStop(),250);}
            else finish(true);
        }
        public void onServiceFound(NsdServiceInfo info){
            if(stopping||finished||!network.network.equals(info.getNetwork())||!type.equals(normalize(info.getServiceType())))return;
            String name=info.getServiceName();
            if(name==null||name.isEmpty()||name.length()>128||name.matches("(?s).*[\\p{Cc}\\p{Cf}].*"))return;
            if(names.contains(name))return;
            if(names.size()>=LIMIT){partial=true;stop(false);return;}
            names.add(name);
        }
        public void onServiceLost(NsdServiceInfo info){
            if(!stopping&&!finished&&network.network.equals(info.getNetwork())&&type.equals(normalize(info.getServiceType())))names.remove(info.getServiceName());
        }
    };
    private boolean retry;
    private static String normalize(String s){return s==null?"":s.endsWith(".")?s.substring(0,s.length()-1):s;}
    ServiceDiscovery(Context c,NetworkInventory.Snapshot network,String type,Completion done){
        manager=(NsdManager)c.getSystemService(Context.NSD_SERVICE);this.network=network;this.type=type;completion=done;
    }
    void start(){
        if(manager==null||!Arrays.asList(TYPES).contains(type)){finish(true);return;}
        handler.postDelayed(timeout,12000);
        try{manager.discoverServices(type,NsdManager.PROTOCOL_DNS_SD,network.network,r->handler.post(r),listener);}
        catch(Exception e){finish(true);}
    }
    void stop(boolean cancel){
        cancelled|=cancel;
        if(finished||stopping)return;
        stopping=true;handler.removeCallbacks(timeout);
        // Request stop even before start callback; callback will retry if still pending.
        requestStop();
    }
    private void requestStop(){
        if(finished)return;
        try{manager.stopServiceDiscovery(listener);}
        catch(Exception e){if(started)finish(true);else handler.postDelayed(()->{if(!finished&&!started)finish(true);},2000);}
    }
    private void finish(boolean error){
        if(finished)return;finished=true;handler.removeCallbacks(timeout);
        completion.done(cancelled||error?Collections.emptyList():new ArrayList<>(names),partial,cancelled||error);
    }
}
