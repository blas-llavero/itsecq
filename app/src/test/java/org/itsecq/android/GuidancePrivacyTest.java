// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

import org.junit.Test;
import static org.junit.Assert.*;

public class GuidancePrivacyTest {
    private final String[] bundled={"Inventory","Access control","Backups"};
    @Test public void onlyCurrentBundledLabels(){
        assertTrue(GuidancePrivacy.permits(false,bundled.clone(),bundled,"ca","ca"));
        assertFalse(GuidancePrivacy.permits(true,bundled.clone(),bundled,"ca","ca"));
        assertFalse(GuidancePrivacy.permits(false,bundled.clone(),bundled,"ca","en"));
    }
    @Test public void rejectsInjectedAuditData(){
        String[] altered=bundled.clone();
        altered[1]="Synthetic private company / internal.example / confidential notes";
        assertFalse(GuidancePrivacy.permits(false,altered,bundled,"ca","ca"));
        assertFalse(GuidancePrivacy.permits(false,new String[]{"Inventory"},bundled,"ca","ca"));
        assertFalse(GuidancePrivacy.permits(false,new String[]{"Backups","Access control","Inventory"},bundled,"ca","ca"));
    }
    @Test public void rejectsMissingContext(){
        assertFalse(GuidancePrivacy.permits(false,null,bundled,"ca","ca"));
        assertFalse(GuidancePrivacy.permits(false,bundled,null,"ca","ca"));
        assertFalse(GuidancePrivacy.permits(false,new String[0],new String[0],"ca","ca"));
        assertFalse(GuidancePrivacy.permits(false,bundled,bundled,null,"ca"));
        assertFalse(GuidancePrivacy.permits(false,bundled,bundled,"",""));
    }
}
