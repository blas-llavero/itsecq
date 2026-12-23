// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

import org.json.JSONException;
import org.json.JSONObject;

/** Optional worksheet metadata. No free text, company data or consent flags. */
final class ReviewBookmark {
    // Stable storage keys, independent of translations and selector positions.
    private static final String[] KEYS={"all","pending","missing","issues","reason","draft","incomplete","followUp"};
    final int index,filter;
    final boolean markedOnly,issuesFirst;

    ReviewBookmark(int index,int filter,boolean markedOnly,boolean issuesFirst){
        this.index=index;
        this.filter=filter;
        this.markedOnly=markedOnly;
        this.issuesFirst=issuesFirst;
    }
    JSONObject encode()throws JSONException{
        return new JSONObject().put("control",index+1).put("filter",KEYS[filter])
            .put("markedOnly",markedOnly).put("issuesFirst",issuesFirst);
    }
    static ReviewBookmark read(JSONObject object,int count){
        if(object==null||object.length()!=4)return null;
        Object number=object.opt("control"),marked=object.opt("markedOnly"),first=object.opt("issuesFirst");
        if(!(number instanceof Integer)||!(marked instanceof Boolean)||!(first instanceof Boolean))return null;
        int control=(Integer)number;
        if(control<1||control>count)return null;
        for(int i=0;i<KEYS.length;i++)if(KEYS[i].equals(object.opt("filter")))
            return new ReviewBookmark(control-1,i,(Boolean)marked,(Boolean)first);
        return null;
    }
}
