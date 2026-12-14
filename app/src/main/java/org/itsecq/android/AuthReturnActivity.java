// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;

/** Browser fallback only; carries no authorization data and never authenticates a session. */
public final class AuthReturnActivity extends Activity {
    private static long expires;
    static synchronized void allowReturn(){expires=SystemClock.elapsedRealtime()+180000L;}
    static synchronized void revokeReturn(){expires=0;}
    static synchronized boolean takeReturn(){return takeReturnAt(SystemClock.elapsedRealtime());}
    static synchronized boolean takeReturnAt(long now){
        if(expires==0||now>=expires){expires=0;return false;}
        expires=0;return true;
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        try{
            Intent incoming=getIntent();Uri uri=incoming==null?null:incoming.getData();
            if(incoming!=null&&Intent.ACTION_VIEW.equals(incoming.getAction())&&uri!=null
                &&"itsecq".equals(uri.getScheme())&&"oauth-return".equals(uri.getEncodedAuthority())
                &&(uri.getEncodedPath()==null||uri.getEncodedPath().isEmpty())
                &&uri.getEncodedQuery()==null&&uri.getEncodedFragment()==null&&takeReturn()){
                startActivity(new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP));
            }
        }finally{finish();}
    }
}
