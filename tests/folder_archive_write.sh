#!/usr/bin/env bash
# SPDX-License-Identifier: Apache-2.0
# Run from repository root: bash tests/folder_archive_write.sh (JDK 17+).
# Test the real saveAudit transaction with disposable, in-memory Android doubles.
# Not an Android storage, Keystore, vault, or same-URI portable export test.
set -eu
d=$(mktemp -d)
trap 'rm -rf "$d"' EXIT
src=app/src/main/java/org/itsecq/android

cat > "$d/Uri.java" <<'JAVA'
package android.net;
public record Uri(String value) {
    public static Uri parse(String value) { return new Uri(value); }
    public String getAuthority() { return "fixture"; }
    public String toString() { return value; }
}
JAVA
cat > "$d/SharedPreferences.java" <<'JAVA'
package android.content;
import java.util.*;
public class SharedPreferences {
    public final Map<String,String> index = new HashMap<>();
    public String getString(String key,String fallback) { return index.getOrDefault(key,fallback); }
    public Editor edit() { return new Editor(); }
    public class Editor {
        String key, value;
        public Editor putString(String k,String v) { key=k; value=v; return this; }
        public boolean commit() { index.put(key,value); return true; }
    }
}
JAVA
cat > "$d/Context.java" <<'JAVA'
package android.content;
public class Context {
    public static final int MODE_PRIVATE=0;
    public final SharedPreferences prefs=new SharedPreferences();
    public final ContentResolver resolver=new ContentResolver();
    public Context getApplicationContext() { return this; }
    public ContentResolver getContentResolver() { return resolver; }
    public SharedPreferences getSharedPreferences(String name,int mode) { return prefs; }
}
JAVA
cat > "$d/ContentResolver.java" <<'JAVA'
package android.content;
import android.net.Uri;
import java.io.*;
import java.util.*;
public class ContentResolver {
    public enum Mode { NORMAL, PARTIAL, INTERRUPT }
    public Mode mode=Mode.NORMAL;
    public final Map<Uri,ByteArrayOutputStream> docs=new HashMap<>();
    public int written;
    public boolean closed;
    public OutputStream openOutputStream(Uri uri,String flags) {
        ByteArrayOutputStream bytes=docs.get(uri);
        bytes.reset();
        written=0;
        closed=false;
        return new OutputStream() {
            public void write(int b) throws IOException {
                if(mode==Mode.PARTIAL && written==7) throw new IOException("Fixture write failure");
                bytes.write(b);
                written++;
            }
            public void close() {
                closed=true;
                if(mode==Mode.INTERRUPT) Thread.currentThread().interrupt();
            }
        };
    }
    public InputStream openInputStream(Uri uri) {
        return new ByteArrayInputStream(docs.get(uri).toByteArray());
    }
}
JAVA
cat > "$d/DocumentsContract.java" <<'JAVA'
package android.provider;
import android.content.ContentResolver;
import android.net.Uri;
import java.io.*;
public class DocumentsContract {
    public static String getTreeDocumentId(Uri tree) { return tree.toString(); }
    public static Uri buildDocumentUriUsingTree(Uri tree,String id) { return tree; }
    public static Uri createDocument(ContentResolver r,Uri tree,String mime,String name) {
        Uri fresh=Uri.parse(tree+"/"+name);
        if(r.docs.putIfAbsent(fresh,new ByteArrayOutputStream())!=null) throw new AssertionError();
        return fresh;
    }
    public static boolean deleteDocument(ContentResolver r,Uri uri) { return r.docs.remove(uri)!=null; }
}
JAVA
# Compile-only types: saveAudit takes ciphertext, never calls configCipher.
cat > "$d/KeyProperties.java" <<'JAVA'
package android.security.keystore;
public class KeyProperties {
    public static final String KEY_ALGORITHM_AES="AES", BLOCK_MODE_GCM="GCM", ENCRYPTION_PADDING_NONE="NoPadding";
    public static final int PURPOSE_ENCRYPT=1, PURPOSE_DECRYPT=2;
}
JAVA
cat > "$d/KeyGenParameterSpec.java" <<'JAVA'
package android.security.keystore;
public class KeyGenParameterSpec implements java.security.spec.AlgorithmParameterSpec {
    public static class Builder {
        public Builder(String key,int purpose) { throw new AssertionError(); }
        public Builder setKeySize(int n) { return this; }
        public Builder setBlockModes(String s) { return this; }
        public Builder setEncryptionPaddings(String s) { return this; }
        public Builder setRandomizedEncryptionRequired(boolean b) { return this; }
        public KeyGenParameterSpec build() { throw new AssertionError(); }
    }
}
JAVA
cat > "$d/ArchiveCheck.java" <<'JAVA'
package org.itsecq.android;
import android.content.Context;
import android.content.ContentResolver.Mode;
import android.net.Uri;
import java.io.*;
import java.util.*;
public class ArchiveCheck {
    static void check(boolean ok) { if(!ok) throw new AssertionError(); }
    static Map<String,String> snapshot(Context context) {
        Map<String,String> result=new TreeMap<>();
        context.resolver.docs.forEach((uri,bytes)->
            result.put(uri.toString(),Base64.getEncoder().encodeToString(bytes.toByteArray())));
        return result;
    }
    public static void main(String[] args) throws Exception {
        Context c=new Context();
        FolderArchive archive=new FolderArchive(c);
        Uri tree=Uri.parse("content://fixture/tree");
        byte[] replacement={9,8,7,6,5,4,3,2,1};
        byte[] original=replacement.clone();
        archive.saveAudit(tree,"one",new byte[]{1,2,3});
        archive.saveAudit(tree,"two",new byte[]{4,5,6});
        var index=Map.copyOf(c.prefs.index);
        var before=snapshot(c);
        check(index.size()==2 && before.size()==2);
        for(Mode mode:List.of(Mode.PARTIAL,Mode.INTERRUPT)) {
            c.resolver.mode=mode;
            try {
                archive.saveAudit(tree,"one",replacement);
                throw new AssertionError("Unexpected success: "+mode);
            } catch(IOException expected) {
                check(Thread.currentThread().isInterrupted()==(mode==Mode.INTERRUPT));
            } finally { Thread.interrupted(); }
            check(c.resolver.closed && c.resolver.written==(mode==Mode.PARTIAL?7:replacement.length));
            check(Arrays.equals(original,replacement));
            check(index.equals(c.prefs.index) && before.equals(snapshot(c)));
            System.out.println(mode+": both committed copies and index unchanged; candidate removed");
        }
        c.resolver.mode=Mode.NORMAL;
        archive.saveAudit(tree,"one",replacement);
        String key="doc:"+tree+":audit-one";
        String next=c.prefs.index.get(key);
        var expected=new TreeMap<>(before);
        check(expected.remove(index.get(key))!=null && !index.get(key).equals(next));
        expected.put(next,Base64.getEncoder().encodeToString(original));
        var updated=new TreeMap<>(index);
        updated.put(key,next);
        check(updated.equals(c.prefs.index) && expected.equals(snapshot(c)));
        System.out.println("Retry replaced only the requested copy");
    }
}
JAVA
java -m jdk.compiler/com.sun.tools.javac.Main -source 17 -target 17 -d "$d" "$src/FolderArchive.java" "$src/VerifiedDocument.java" "$d"/*.java
java -cp "$d" org.itsecq.android.ArchiveCheck
