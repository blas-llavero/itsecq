// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

/** Literal non-overlapping search. Preserve UTF-16 offsets for Android text spans. */
final class ReportSearch {
    private final char[] text;
    private final int[] offsets;
    private int count,length,position;

    ReportSearch(String report){
        text=report.toCharArray();
        for(int i=0;i<text.length;i++)text[i]=fold(text[i]);
        offsets=new int[text.length];
    }
    private static char fold(char c){
        return Character.toLowerCase(Character.toUpperCase(c));
    }
    void find(String query){
        position=count=0;
        length=query.length();
        if(length==0||length>text.length)return;
        // Prefix table keeps typing responsive even for repeated text in long reports.
        char[] pattern=query.toCharArray();
        for(int i=0;i<length;i++)pattern[i]=fold(pattern[i]);
        int[] prefix=new int[length];
        for(int i=1,j=0;i<length;i++){
            while(j>0&&pattern[i]!=pattern[j])j=prefix[j-1];
            if(pattern[i]==pattern[j])j++;
            prefix[i]=j;
        }
        for(int i=0,j=0;i<text.length;i++){
            while(j>0&&text[i]!=pattern[j])j=prefix[j-1];
            if(text[i]==pattern[j])j++;
            if(j==length){
                offsets[count++]=i+1-length;
                j=0;
            }
        }
    }
    int count(){return count;}
    int current(){return count==0?0:position+1;}
    int start(){return count==0?-1:offsets[position];}
    int end(){return count==0?-1:start()+length;}
    void move(int delta){if(position+delta>=0&&position+delta<count)position+=delta;}
}
