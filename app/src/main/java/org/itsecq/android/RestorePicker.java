// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

import android.content.Context;
import android.widget.*;
import java.util.ArrayList;
import java.util.List;

/** Pick validated entries by position, even when two audits have the same title. */
final class RestorePicker extends LinearLayout {
    final List<CheckBox> rows=new ArrayList<>();
    final CheckBox prefs;
    final Button toggle;
    private final TextView summary;
    private final int room;
    private Button apply;

    RestorePicker(Context context,List<String> labels,int room){
        this(context,labels,room,java.util.Collections.emptyList(),0);
    }
    RestorePicker(Context context,List<String> labels,int room,List<String> skipped,int unreadable){
        super(context);
        this.room=room;
        setOrientation(VERTICAL);
        int pad=Math.round(16*getResources().getDisplayMetrics().density);
        setPadding(pad,pad/2,pad,0);
        summary=new TextView(context);
        summary.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        addView(summary);
        ScrollView scroll=new ScrollView(context);
        LinearLayout list=new LinearLayout(context);
        list.setOrientation(VERTICAL);
        scroll.addView(list);
        addView(scroll,new LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT,1));
        TextView notice=new TextView(context);
        notice.setText(R.string.bundle_confirm);
        list.addView(notice);
        if(unreadable>0){
            TextView warning=new TextView(context);
            warning.setText(context.getString(R.string.restore_unreadable,unreadable));
            list.addView(warning);
        }
        if(!skipped.isEmpty()){
            Button duplicates=new Button(context);
            duplicates.setText(context.getString(R.string.restore_skipped,skipped.size()));
            list.addView(duplicates);
            TextView details=new TextView(context);
            details.setText(android.text.TextUtils.join("\n\n",skipped));
            details.setTextIsSelectable(true);
            details.setVisibility(GONE);
            list.addView(details);
            duplicates.setOnClickListener(v->details.setVisibility(details.getVisibility()==GONE?VISIBLE:GONE));
        }
        if(labels.size()>room){
            TextView capacity=new TextView(context);
            capacity.setText(context.getString(R.string.bundle_capacity,labels.size(),room));
            list.addView(capacity);
        }
        toggle=new Button(context);
        list.addView(toggle);
        for(String label:labels){
            CheckBox row=new CheckBox(context);
            row.setText(label);
            row.setChecked(labels.size()<=room);
            rows.add(row);
            list.addView(row);
        }
        prefs=new CheckBox(context);
        prefs.setText(R.string.bundle_preferences);
        list.addView(prefs);
        toggle.setOnClickListener(v->{
            boolean all=count()==0;
            for(CheckBox row:rows)row.setChecked(all);
        });
        for(CheckBox row:rows)row.setOnCheckedChangeListener((v,on)->refresh());
        prefs.setOnCheckedChangeListener((v,on)->refresh());
        refresh();
    }
    void bind(Button button){apply=button;refresh();}
    private int count(){
        int n=0;
        for(CheckBox row:rows)if(row.isChecked())n++;
        return n;
    }
    boolean valid(){
        int n=count();
        return n<=room&&(n>0||prefs.isChecked());
    }
    private void refresh(){
        int n=count();
        summary.setText(getContext().getString(R.string.restore_summary,n,rows.size(),room));
        toggle.setText(n==0?R.string.restore_all:R.string.restore_none);
        toggle.setVisibility(rows.isEmpty()||room==0?GONE:VISIBLE);
        toggle.setEnabled(n>0||room>=rows.size());
        for(CheckBox row:rows)row.setEnabled(row.isChecked()||n<room);
        if(apply!=null)apply.setEnabled(valid());
    }
    BackupBundle selection(BackupBundle source){
        if(!valid()||source.audits.size()!=rows.size())throw new IllegalStateException();
        List<String> selected=new ArrayList<>();
        for(int i=0;i<rows.size();i++)if(rows.get(i).isChecked())selected.add(source.audits.get(i));
        return new BackupBundle(source.config,selected);
    }
}
