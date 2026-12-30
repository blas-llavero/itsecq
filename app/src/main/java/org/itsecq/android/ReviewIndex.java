// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/** Read-only worksheet navigation. A note is never treated as proof of compliance. */
final class ReviewIndex {
    static final int ALL=0, PENDING=1, MISSING=2, ISSUES=3, REASON=4, DRAFT=5, INCOMPLETE=6, FOLLOW_UP=7, MARKED=8, FILTERS=9;
    // Count each matching visible control in every applicable category.
    static final class Counts {
        final int[] all=new int[FILTERS],marked=new int[FILTERS];
        void clear(){java.util.Arrays.fill(all,0);java.util.Arrays.fill(marked,0);}
        void add(int state,boolean noted,boolean checked){
            for(int f=0;f<FILTERS;f++){
                if(!includes(f,state,noted,checked))continue;
                all[f]++;
                if(checked)marked[f]++;
            }
        }
        int count(int filter,boolean onlyMarked){
            return onlyMarked?marked[filter]:all[filter];
        }
    }
    // Each batch contains only additions. Its lifetime is one open index.
    static final class MarkHistory {
        private final java.util.ArrayDeque<java.util.BitSet> batches=new java.util.ArrayDeque<>();
        private final java.util.ArrayDeque<java.util.BitSet> undone=new java.util.ArrayDeque<>();
        int redoSize(){return undone.isEmpty()?0:undone.peek().cardinality();}
        String undoNumbers(){return numbers(batches.peek());}
        String redoNumbers(){return numbers(undone.peek());}
        static String numbers(java.util.BitSet rows){
            if(rows==null)return "";
            StringBuilder result=new StringBuilder();
            for(int i=rows.nextSetBit(0);i>=0;){
                int end=rows.nextClearBit(i);
                addNumber(result,i+1);
                if(end>i+1)result.append('–').append(end);
                i=rows.nextSetBit(end);
            }
            return result.toString();
        }
        int lastSize(){return batches.isEmpty()?0:batches.peek().cardinality();}
        void apply(java.util.BitSet results,boolean[] marked){
            java.util.BitSet added=new java.util.BitSet();
            for(int i=results.nextSetBit(0);i>=0;i=results.nextSetBit(i+1)){
                if(marked[i])continue;
                marked[i]=true;
                added.set(i);
            }
            if(!added.isEmpty()){
                batches.push(added);
                undone.clear();
            }
        }
        void undo(boolean[] marked){
            if(batches.isEmpty())return;
            java.util.BitSet added=batches.pop();
            undone.push(added);
            for(int i=added.nextSetBit(0);i>=0;i=added.nextSetBit(i+1))marked[i]=false;
        }
        void redo(boolean[] marked){
            if(undone.isEmpty())return;
            java.util.BitSet added=undone.pop();
            batches.push(added);
            for(int i=added.nextSetBit(0);i>=0;i=added.nextSetBit(i+1))marked[i]=true;
        }
    }
    // Keep a stable order while stepping through edits. Rebuild on returning to the list.
    static final class Order {
        final boolean issuesFirst;
        final int[] rows;
        Order(int[] states,boolean issuesFirst){
            this.issuesFirst=issuesFirst;
            rows=new int[states.length];
            int next=0;
            for(int group=0;group<3;group++){
                for(int i=0;i<states.length;i++){
                    int rank=!issuesFirst?0:states[i]==3?0:states[i]==2?1:2;
                    if(rank==group)rows[next++]=i;
                }
            }
        }
        int position(int index){
            for(int p=0;p<rows.length;p++)if(rows[p]==index)return p;
            throw new IllegalArgumentException("Invalid control index");
        }
    }
    static final class Cursor {
        final int previous,next,position,total,resume;
        Cursor(Order order,int current,java.util.function.IntPredicate matches){
            int before=-1,after=-1,number=0,count=0;
            boolean passed=false;
            for(int i:order.rows){
                if(i==current)passed=true;
                if(!matches.test(i))continue;
                count++;
                if(i==current)number=count;
                else if(!passed)before=i;
                else if(after<0)after=i;
            }
            previous=before;
            next=after;
            position=number;
            total=count;
            resume=number>0?current:after>=0?after:before;
        }
    }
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
    private static final Pattern REFERENCES=Pattern.compile("[\\p{Nd}\\s\\p{Z},،、，–-]+");
    private static final Pattern SPACE=Pattern.compile("[\\s\\p{Z}]+");
    // Parse once per search. Never expand ranges supplied by the user.
    static java.util.function.BiPredicate<Integer,String> search(String query){
        String term=key(query);
        if(term.isEmpty())return (number,title)->true;
        if(REFERENCES.matcher(term).matches()&&term.codePoints().anyMatch(Character::isDigit)){
            String[] parts=SPACE.matcher(term).replaceAll(" ").trim().split("[,،、，]",-1);
            int[] starts=new int[parts.length],ends=new int[parts.length];
            try{
                for(int i=0;i<parts.length;i++){
                    String[] bounds=parts[i].split("[-–]",-1);
                    if(bounds.length>2)return (n,t)->false;
                    starts[i]=Integer.parseInt(bounds[0].trim());
                    ends[i]=bounds.length==1?starts[i]:Integer.parseInt(bounds[1].trim());
                    if(starts[i]<1||ends[i]<starts[i])return (n,t)->false;
                }
            }catch(NumberFormatException invalid){return (n,t)->false;}
            return (number,title)->{
                for(int i=0;i<starts.length;i++)if(number>=starts[i]&&number<=ends[i])return true;
                return false;
            };
        }
        return (number,title)->titleMatches(term,title);
    }
    static boolean matches(String query,int number,String title){
        return search(query).test(number,title);
    }
    private static boolean titleMatches(String term,String title){
        String normalized=key(title);
        for(String word:term.split("[\\s\\p{Z}]+")){
            if(!normalized.contains(word))return false;
        }
        return true;
    }
    // Only one-based worksheet references enter this summary. A failed or partial
    // assessment may also require documentation, so rows need not be disjoint.
    static String followUp(int[] states,boolean[] noted,String[] labels,String[] filters){
        String[] headings={labels[3],labels[2],filters[MISSING],filters[REASON],filters[DRAFT],labels[0]};
        StringBuilder[] groups=new StringBuilder[headings.length];
        for(int i=0;i<groups.length;i++)groups[i]=new StringBuilder();
        for(int i=0;i<states.length;i++){
            int state=states[i];
            if(state==3)addNumber(groups[0],i+1);
            if(state==2)addNumber(groups[1],i+1);
            if(includes(MISSING,state,noted[i]))addNumber(groups[2],i+1);
            if(includes(REASON,state,noted[i]))addNumber(groups[3],i+1);
            if(includes(DRAFT,state,noted[i]))addNumber(groups[4],i+1);
            if(includes(PENDING,state,noted[i]))addNumber(groups[5],i+1);
        }
        StringBuilder result=new StringBuilder();
        for(int i=0;i<groups.length;i++)if(groups[i].length()>0)
            result.append(headings[i]).append(" · ").append(groups[i]).append('\n');
        return result.toString();
    }
    private static void addNumber(StringBuilder row,int number){
        if(row.length()>0)row.append(", ");
        row.append(number);
    }
    static boolean includes(int filter,int state,boolean hasNote){
        return includes(filter,state,hasNote,false);
    }
    static boolean includes(int filter,int state,boolean hasNote,boolean marked){
        switch(filter){
            case ALL:return true;
            case MARKED:return marked;
            case FOLLOW_UP:
                return marked||includes(PENDING,state,hasNote)||includes(ISSUES,state,hasNote)
                    ||includes(INCOMPLETE,state,hasNote);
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
