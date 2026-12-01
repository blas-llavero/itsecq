// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.LinkProperties;
import android.net.LinkAddress;
import android.net.RouteInfo;
import java.io.IOException;
import java.net.InetAddress;
import java.util.*;

/** Passive reading of OS-provided link configuration. No probes or name lookups. */
final class NetworkInventory {
    static final class Candidate {
        final String role,addresses;
        Candidate(String role,String addresses){this.role=role;this.addresses=addresses;}
        String key(){return role+"|"+addresses;}
    }
    static final class Snapshot {
        final Network network;
        final String iface,transport,dns,checked;
        final List<Candidate> candidates;
        Snapshot(Network n,String i,String t,String dns,List<Candidate> list){
            network=n;iface=i;transport=t;this.dns=dns;
            candidates=Collections.unmodifiableList(new ArrayList<>(list));checked=java.time.Instant.now().toString();
        }
        boolean sameConfiguration(Snapshot other){
            if(!network.equals(other.network)||!iface.equals(other.iface)||!transport.equals(other.transport)||!dns.equals(other.dns)||candidates.size()!=other.candidates.size())return false;
            for(int i=0;i<candidates.size();i++)if(!candidates.get(i).key().equals(other.candidates.get(i).key()))return false;
            return true;
        }
    }
    private static boolean usable(InetAddress addr){
        return addr!=null&&!addr.isAnyLocalAddress()&&!addr.isLoopbackAddress()&&!addr.isMulticastAddress();
    }
    private static String numeric(InetAddress a){return a.getHostAddress();}
    private static void limit(Set<String> values)throws IOException{if(values.size()>16)throw new IOException("Too many addresses");}
    static Snapshot read(Context context)throws IOException{
        ConnectivityManager manager=(ConnectivityManager)context.getSystemService(Context.CONNECTIVITY_SERVICE);
        if(manager==null)throw new IOException("Unavailable");
        Network n=manager.getActiveNetwork();if(n==null)throw new IOException("No network");
        NetworkCapabilities caps=manager.getNetworkCapabilities(n);
        LinkProperties lp=manager.getLinkProperties(n);
        if(caps==null||lp==null||caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
            ||!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN))throw new IOException("Unsupported network");
        boolean wifi=caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI),ethernet=caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET);
        if(wifi==ethernet||caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR))throw new IOException("Unsupported transport");
        String iface=lp.getInterfaceName();
        if(iface==null||!iface.matches("[A-Za-z0-9_.-]{1,64}"))throw new IOException("Interface");
        Set<String> own=new TreeSet<>(),gateways=new TreeSet<>(),dns=new TreeSet<>();
        for(LinkAddress a:lp.getLinkAddresses())if(usable(a.getAddress())){own.add(numeric(a.getAddress())+"/"+a.getPrefixLength());limit(own);}
        for(RouteInfo route:lp.getRoutes()){
            if(route.isDefaultRoute()&&iface.equals(route.getInterface())&&usable(route.getGateway())){gateways.add(numeric(route.getGateway()));limit(gateways);}
        }
        for(InetAddress a:lp.getDnsServers())if(usable(a)){dns.add(numeric(a));limit(dns);}
        if(!n.equals(manager.getActiveNetwork())||own.isEmpty())throw new IOException("Network changed or no addresses");
        List<Candidate> list=new ArrayList<>();
        list.add(new Candidate("local",String.join(", ",own)));
        // A gateway is only a configured next hop; not a verified live device.
        for(String gateway:gateways)list.add(new Candidate("gateway",gateway));
        return new Snapshot(n,iface,wifi?"Wi-Fi":"Ethernet",String.join(", ",dns),list);
    }
}
