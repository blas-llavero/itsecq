// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

/** Append-only profile IDs. Indices refer to asset_categories and controls, never to scores. */
final class CompanyProfile {
    static final String[] SIZES={"unspecified","small","medium","large"};
    static final String[] SECTORS={"general","retail","hospitality","health","education","industry",
        "construction","transport","finance","services","software","data","public","agriculture","energy","nonprofit",
        "repair","real_estate","sports","media","food","personal_care"};
    static int index(String[] keys,String key){
        for(int i=0;i<keys.length;i++)if(keys[i].equals(key))return i;
        return 0;
    }
    private static final int[][] ASSETS={
        {},{3,8},{3,8,11},{1,4,8,11},{1,3,8},{1,8,11},{3,11},{8,11},{1,3,4,8},
        {3,4},{1,3,8,9},{1,3,4,5,8,9},{1,4,8},{11},{1,4,11},{3,4,8},
        {8,11},{3,4},{3,8,11},{1,3,4},{8,11},{3,8}
    };
    private static final int[][] CONTROLS={
        {},{2,11,13,20,22},{10,11,13,15,26},{2,4,5,10,18,26,29},{5,10,13,15,20},
        {13,14,16,25,26,29},{11,14,26},{13,14,22,26,29},{4,5,10,13,18,22,25,28,29},
        {5,10,14,20},{3,5,20,21,22,23},{3,4,5,10,20,21,22,23,28},{4,10,18,22,26,29},
        {13,14,15,26},{13,14,16,18,25,26,29},{5,10,11,20,22},
        {13,14,26},{4,5,10,20},{10,13,26},{4,14,20,29},{13,26,29},{5,10,20}
    };
    private static final int[][] PRIORITIES={
        {1,6,9},{13,22,11},{15,13,10},{4,5,29},{5,15,20},{13,14,29},
        {14,26,17},{14,22,29},{18,25,28},{5,14,10},{23,22,3},{28,4,3},
        {18,10,22},{13,15,26},{29,25,14},{5,10,11},
        {14,13,26},{20,5,10},{26,13,10},{6,20,29},{29,13,26},{10,5,20}
    };
    // A missing size retains the original full example. Sector prompts need review.
    static int[] demoStates(int size,int sector){
        int[] states={1,3,2,1,1,2,3,2,1,3,2,2,1,1,1,2,1,1,1,1,1,1,2,1,1,2,2,1,1,2};
        if(size!=0){
            CompanyProfile profile=new CompanyProfile(size,sector,false);
            for(int i=0;i<states.length;i++)if(!profile.controls[i])states[i]=0;
        }
        if(sector!=0)for(int i:priorities(sector))if(states[i]!=3)states[i]=0;
        return states;
    }
    static int[] priorities(int sector){return PRIORITIES[sector].clone();}
    private static boolean has(int[] set,int value){
        for(int i:set)if(i==value)return true;
        return false;
    }
    final boolean[] assets=new boolean[12],controls=new boolean[30];
    // Stable identifiers for optional activities shared across sectors.
    enum Activity {
        online_sales(new int[]{3,8},new int[]{2,11,20,22}),
        remote_work(new int[]{3,6},new int[]{14,17,18}),
        guest_wifi(new int[]{0},new int[]{13,15}),
        connected_equipment(new int[]{0,11},new int[]{13,14,26,29}),
        analytics(new int[]{4,5},new int[]{3,4,10,28}),
        development(new int[]{8,9},new int[]{3,21,22,23}),
        multiple_sites(new int[]{0,11},new int[]{13,14,25,26,29}),
        payment_terminals(new int[]{0,2,8},new int[]{2,11,13,26});

        final int[] assets,controls;
        Activity(int[] assets,int[] controls){this.assets=assets;this.controls=controls;}
    }
    CompanyProfile(int size,int sector,boolean full){
        this(size,sector,full,java.util.Collections.emptySet());
    }
    CompanyProfile(int size,int sector,boolean full,java.util.Set<Activity> activities){
        boolean all=full||(size==0&&sector==0&&activities.isEmpty());
        int[] baseAssets={0,2,6,7,10},midAssets={1,3,4},largeAssets={8,11};
        int[] base={0,1,2,6,7,8,9,11,12,15,17,19,24,27};
        int[] mid={4,10,13,14,18,26},large={5,16,20,22,25,29};
        for(int i=0;i<assets.length;i++)assets[i]=all||has(baseAssets,i)||has(ASSETS[sector],i)
            ||(size>=2&&has(midAssets,i))||(size>=3&&has(largeAssets,i));
        for(int i=0;i<controls.length;i++)controls[i]=all||has(base,i)||has(CONTROLS[sector],i)
            ||(size>=2&&has(mid,i))||(size>=3&&has(large,i));
        for(Activity activity:activities){
            for(int i:activity.assets)assets[i]=true;
            for(int i:activity.controls)controls[i]=true;
        }
    }
}
