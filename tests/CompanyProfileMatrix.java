// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

import java.util.EnumSet;
import org.itsecq.android.CompanyProfile.Activity;

public final class CompanyProfileMatrix {
    private static void check(boolean value){
        if(!value)throw new AssertionError("Profile coverage regression");
    }
    public static void main(String[] args){
        int tested=0;
        Activity[] options=Activity.values();
        for(int sector=0;sector<CompanyProfile.SECTORS.length;sector++){
            int previousCount=0;
            for(int size=0;size<=3;size++){
                int[] states=CompanyProfile.demoStates(size,sector);
                check(states.length==30&&states[1]==3&&states[6]==3&&states[9]==3);
                int assessed=0;
                for(int state:states)if(state!=0)assessed++;
                if(size!=0){check(assessed>=previousCount);previousCount=assessed;}
                if(sector!=0)for(int i:CompanyProfile.priorities(sector))check(states[i]==0||states[i]==3);
                states[1]=0;
                check(CompanyProfile.demoStates(size,sector)[1]==3);
            }
            for(int mask=0;mask<(1<<options.length);mask++){
                EnumSet<Activity> selected=EnumSet.noneOf(Activity.class);
                for(Activity a:options)if((mask&(1<<a.ordinal()))!=0)selected.add(a);
                CompanyProfile previous=null;
                for(int size=0;size<=3;size++){
                    CompanyProfile plan=new CompanyProfile(size,sector,false,selected);
                    CompanyProfile full=new CompanyProfile(size,sector,true,selected);
                    CompanyProfile base=new CompanyProfile(size,sector,false);
                    for(int i:CompanyProfile.priorities(sector))check(plan.controls[i]);
                    for(Activity a:selected){
                        for(int i:a.assets)check(plan.assets[i]);
                        for(int i:a.controls)check(plan.controls[i]);
                    }
                    for(int i=0;i<30;i++){
                        check(full.controls[i]);
                        if(size>0)check(!base.controls[i]||plan.controls[i]);
                        if(size>1)check(!previous.controls[i]||plan.controls[i]);
                        if(i<12){
                            check(full.assets[i]);
                            if(size>0)check(!base.assets[i]||plan.assets[i]);
                            if(size>1)check(!previous.assets[i]||plan.assets[i]);
                        }
                    }
                    previous=plan;
                    tested++;
                }
            }
        }
        CompanyProfile shop=new CompanyProfile(1,1,false,EnumSet.of(Activity.remote_work,Activity.online_sales));
        check(shop.controls[14]&&shop.controls[18]&&shop.controls[22]&&!shop.assets[5]);
        check(new CompanyProfile(1,1,false,EnumSet.of(Activity.analytics)).assets[5]);
        System.out.println(tested+" profiles passed");
    }
}
