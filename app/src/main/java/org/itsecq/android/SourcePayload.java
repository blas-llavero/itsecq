// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import org.json.*;

/** Bounded wire decoding before parsing untrusted public-source JSON. */
final class SourcePayload {
    static JSONObject readObject(InputStream input,int limit)throws IOException,JSONException{
        if(input==null||limit<1||limit>8*1024*1024)throw new IOException("Input");
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        byte[] buf=new byte[8192];
        while(true){
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
            int n=input.read(buf);
            if(n==-1)break;
            if(n==0||out.size()+n>limit)throw new IOException("Size");
            out.write(buf,0,n);
        }
        String text=StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(out.toByteArray())).toString();
        return parseObject(text,limit);
    }
    static JSONObject parseObject(String text,int limit)throws IOException,JSONException{
        if(text==null||limit<1||limit>8*1024*1024||text.length()>limit||text.getBytes(StandardCharsets.UTF_8).length>limit)throw new IOException("Size");
        int depth=0,numberChars=0;boolean quoted=false,escaped=false;
        for(int i=0;i<text.length();i++){
            char ch=text.charAt(i);
            if(!quoted&&(ch>='0'&&ch<='9'||ch=='+'||ch=='-'||ch=='.'||ch=='e'||ch=='E')){
                if(++numberChars>1000)throw new IOException("Numeric token limit");
            }else numberChars=0;
            if(quoted){
                if(ch<32)throw new IOException("Control character");
                if(escaped)escaped=false;
                else if(ch=='\\')escaped=true;
                else if(ch=='"')quoted=false;
            }else if(ch=='"')quoted=true;
            else if(ch=='{'||ch=='['){if(++depth>48)throw new IOException("Nesting");}
            else if(ch=='}'||ch==']'){if(--depth<0)throw new IOException("Nesting");}
            else if(ch=='\''||ch=='/'||ch=='#'||ch=='\0')throw new IOException("Unexpected character");
        }
        if(quoted||depth!=0)throw new IOException("Incomplete JSON");
        JSONTokener tok=new JSONTokener(text);
        Object value=tok.nextValue();
        if(!(value instanceof JSONObject)||tok.nextClean()!=0)throw new IOException("JSON object expected");
        return (JSONObject)value;
    }
}
