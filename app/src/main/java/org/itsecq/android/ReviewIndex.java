// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/** Read-only worksheet navigation. A note is never treated as proof of compliance. */
final class ReviewIndex {
    static final int ALL=0, PENDING=1, MISSING=2, ISSUES=3, REASON=4, DRAFT=5, INCOMPLETE=6, MARKED=7, FILTERS=8;
    private static final Pattern ACCENTS=Pattern.compile("[\\u0300-\\u036f]+");
    private static String key(String value){
        String lower=value.trim().toLowerCase(Locale.ROOT);
        return ACCENTS.matcher(Normalizer.normalize(lower,Normalizer.Form.NFD)).replaceAll("");
    }
    // A pasted non-breaking space or direction marker alone is not a note.
    static boolean hasNote(CharSequence text){
        for(int i=0;i<text.length();){
            int cp=Character.codePointAt(text,i);
            if(!Character.isWhitespace(cp)&&!Character.isSpaceChar(cp)
                    &&!Character.isISOControl(cp)&&Character.getType(cp)!=Character.FORMAT)return true;
            i+=Character.charCount(cp);
        }
        return false;
    }
    static boolean matches(String query,int number,String title){
        String term=key(query);
        if(term.isEmpty())return true;
        // Handle local decimal digits without treating "1" as a prefix of "10".
        if(Character.isDigit(term.charAt(0))){
            try{return Integer.parseInt(term)==number;}
            catch(NumberFormatException ignored){ /* e.g. 2FA */ }
        }
        String normalized=key(title);
        for(String word:term.split("[\\s\\p{Z}]+")){
            if(!normalized.contains(word))return false;
        }
        return true;
    }
    static boolean includes(int filter,int state,boolean hasNote){
        return includes(filter,state,hasNote,false);
    }
    static boolean includes(int filter,int state,boolean hasNote,boolean marked){
        switch(filter){
            case ALL:return true;
            case MARKED:return marked;
            case DRAFT:return state<=0&&hasNote;
            case INCOMPLETE:
                return includes(DRAFT,state,hasNote)||includes(MISSING,state,hasNote)||includes(REASON,state,hasNote);
            case PENDING:return state<=0;
            case MISSING:return state>=1&&state<=3&&!hasNote;
            case ISSUES:return state==2||state==3;
            case REASON:return state==4&&!hasNote;
            default:throw new IllegalArgumentException("Invalid control filter");
        }
    }
}
