// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class ReviewBookmarkTest {
    @Test public void roundTrip()throws Exception{
        for(int i=0;i<30;i++)for(int f=0;f<ReviewIndex.MARKED;f++)for(int flags=0;flags<4;flags++){
            ReviewBookmark original=new ReviewBookmark(i,f,(flags&1)!=0,(flags&2)!=0);
            JSONObject json=new JSONObject(original.encode().toString());
            assertEquals(4,json.length());
            ReviewBookmark restored=ReviewBookmark.read(json,30);
            assertNotNull(restored);
            assertEquals(i,restored.index);assertEquals(f,restored.filter);
            assertEquals(original.markedOnly,restored.markedOnly);
            assertEquals(original.issuesFirst,restored.issuesFirst);
        }
    }
    @Test public void ignoreMissingOrUntrustedMetadata()throws Exception{
        assertNull(ReviewBookmark.read(null,30));
        JSONObject j=new ReviewBookmark(0,ReviewIndex.FOLLOW_UP,true,false).encode();
        for(Object value:new Object[]{0,-1,31,1.5,"1",4294967297L})
            assertNull(ReviewBookmark.read(j.put("control",value),30));
        assertNull(ReviewBookmark.read(j.put("control",1).put("filter","future"),30));
        assertNull(ReviewBookmark.read(j.put("filter","pending").put("markedOnly","true"),30));
        assertNull(ReviewBookmark.read(j.put("markedOnly",true).put("query","private"),30));
    }
}
