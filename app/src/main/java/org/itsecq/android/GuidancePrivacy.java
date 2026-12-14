// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

import java.util.Arrays;

/** Only current bundled control labels may be used for sequential AI guidance. */
final class GuidancePrivacy {
    private GuidancePrivacy(){}
    static boolean permits(boolean restored,String[] requested,String[] bundled,String language,String currentLanguage){
        return !restored&&requested!=null&&bundled!=null&&requested.length>0
            &&language!=null&&!language.isEmpty()&&language.equals(currentLanguage)
            &&Arrays.equals(requested,bundled);
    }
}
