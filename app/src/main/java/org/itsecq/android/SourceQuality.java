// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;
import java.io.IOException;
import java.util.Set;

/** Fail closed for malformed source envelopes; completeness is not proof of safety. */
final class SourceQuality {
    static final int VERSION=1;
    static void requireSuccess(int status)throws IOException{
        if(status!=200)throw new IOException("HTTP "+status);
    }
    static int integer(Object value)throws IOException{
        if(!(value instanceof Number))throw new IOException("Integer");
        double n=((Number)value).doubleValue();
        if(!Double.isFinite(n)||n<0||n>Integer.MAX_VALUE||n!=Math.floor(n))throw new IOException("Integer");
        return (int)n;
    }
    static void osvEnvelope(int fields,boolean hasRows,boolean validRows,boolean hasToken,boolean validToken,boolean error)throws IOException{
        if(error||(hasRows&&!validRows)||(hasToken&&!validToken)||(fields>0&&!hasRows&&!hasToken))throw new IOException("OSV schema");
    }
    static void nextToken(String token,Set<String> seen)throws IOException{
        if(token.length()>8192||(!token.isEmpty()&&!seen.add(token)))throw new IOException("Pagination");
    }
    static boolean nvdPartial(int total,int start,int pageSize,int rows,boolean duplicate)throws IOException{
        if(total<0||start!=0||pageSize<0||pageSize>100||rows<0||rows>100||rows>total||rows>pageSize||(total>0&&rows==0))throw new IOException("NVD schema");
        return duplicate||total>rows||pageSize!=rows;
    }
    static boolean comparable(int version,boolean stopped,boolean truncated,int state,int expected,int retained,boolean dated){
        return version==VERSION&&!stopped&&!truncated&&state==1&&expected>=0&&expected==retained&&dated;
    }
}
