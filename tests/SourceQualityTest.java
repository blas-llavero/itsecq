// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;
import java.io.IOException;
import java.util.*;
public final class SourceQualityTest {
    interface Checked {void run()throws IOException;}
    static void check(boolean b){if(!b)throw new AssertionError();}
    static void reject(Checked fn)throws IOException{try{fn.run();throw new AssertionError("Invalid input accepted");}catch(IOException expected){}}
    public static void main(String[] args)throws Exception{
        SourceQuality.osvEnvelope(0,false,false,false,false,false);
        SourceQuality.osvEnvelope(1,true,true,false,false,false);
        SourceQuality.osvEnvelope(1,false,false,true,true,false);
        reject(()->SourceQuality.osvEnvelope(1,false,false,false,false,false));
        reject(()->SourceQuality.osvEnvelope(1,true,false,false,false,false));
        reject(()->SourceQuality.osvEnvelope(1,false,false,true,false,false));
        reject(()->SourceQuality.osvEnvelope(1,true,true,false,false,true));
        Set<String> tokens=new HashSet<>();SourceQuality.nextToken("next",tokens);
        reject(()->SourceQuality.nextToken("next",tokens));
        reject(()->SourceQuality.nextToken("x".repeat(8193),tokens));
        check(SourceQuality.integer(0)==0&&SourceQuality.integer(5L)==5);
        reject(()->SourceQuality.integer("5"));reject(()->SourceQuality.integer(1.5));
        reject(()->SourceQuality.integer(Double.NaN));reject(()->SourceQuality.integer(-1));
        check(!SourceQuality.nvdPartial(0,0,0,0,false));
        check(!SourceQuality.nvdPartial(2,0,2,2,false));
        check(SourceQuality.nvdPartial(2,0,2,2,true));
        check(SourceQuality.nvdPartial(101,0,100,100,false));
        check(SourceQuality.nvdPartial(3,0,4,3,false));
        reject(()->SourceQuality.nvdPartial(1,0,0,0,false));
        reject(()->SourceQuality.nvdPartial(1,1,1,1,false));
        reject(()->SourceQuality.nvdPartial(1,0,0,1,false));
        check(SourceQuality.comparable(1,false,false,1,0,0,true));
        check(!SourceQuality.comparable(0,false,false,1,0,0,true));
        check(!SourceQuality.comparable(1,true,false,1,1,1,true));
        check(!SourceQuality.comparable(1,false,true,1,1,1,true));
        check(!SourceQuality.comparable(1,false,false,3,1,1,true));
        check(!SourceQuality.comparable(1,false,false,1,2,1,true));
        check(!SourceQuality.comparable(1,false,false,1,0,0,false));
    }
}
