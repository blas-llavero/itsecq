// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;
public final class CollectorLinkTest {
    public static void main(String[] args){
        for(String ip:new String[]{"10.1.2.3","172.16.0.1","172.31.0.1","192.168.1.2"})
            if(!CollectorLink.privateIpv4(ip))throw new AssertionError(ip);
        for(String ip:new String[]{"127.0.0.1","172.32.0.1","8.8.8.8","192.168.01.1","0.0.0.0","localhost","::1","10.0.0.256","10.1.1.1/path"})
            if(CollectorLink.privateIpv4(ip))throw new AssertionError(ip);
        String pin="ab".repeat(32);
        if(!CollectorLink.hex64(pin)||CollectorLink.pinBytes(pin).length!=32||CollectorLink.pinBytes(pin)[0]!=(byte)0xab||CollectorLink.hex64(pin+"x"))throw new AssertionError("pin");
    }
}
