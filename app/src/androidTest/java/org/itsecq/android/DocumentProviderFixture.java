// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

import android.annotation.TargetApi;
import android.content.ContentProvider;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.pm.ProviderInfo;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.RandomAccessFile;

/** Private in-process provider with one temporary synthetic record. */
@TargetApi(29)
final class DocumentProviderFixture extends ContentProvider {
    private static final Uri DOCUMENT=Uri.parse("content://org.itsecq.fixture/record");
    private final File record;
    private boolean revoked,truncate;

    private DocumentProviderFixture(File record){this.record=record;}
    @Override public boolean onCreate(){return true;}
    @Override public String getType(Uri uri){return "application/octet-stream";}
    @Override public Cursor query(Uri uri,String[] fields,String filter,String[] args,String sort){throw new UnsupportedOperationException();}
    @Override public Uri insert(Uri uri,ContentValues values){throw new UnsupportedOperationException();}
    @Override public int update(Uri uri,ContentValues values,String where,String[] args){throw new UnsupportedOperationException();}
    @Override public int delete(Uri uri,String where,String[] args){throw new UnsupportedOperationException();}

    @Override public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
        if(!DOCUMENT.equals(uri))throw new FileNotFoundException();
        if("r".equals(mode)){
            if(revoked)throw new SecurityException("Synthetic permission loss");
            if(truncate)try(RandomAccessFile out=new RandomAccessFile(record,"rw")){
                out.setLength(1);
            }catch(IOException failure){throw new AssertionError(failure);}
        }
        return ParcelFileDescriptor.open(record,ParcelFileDescriptor.parseMode(mode));
    }

    private static void write(ContentResolver resolver,byte[] bytes)throws IOException{
        VerifiedDocument.write(bytes,()->resolver.openOutputStream(DOCUMENT,"wt"),
                ()->resolver.openInputStream(DOCUMENT));
    }

    static void run(Context context)throws IOException{
        File file=File.createTempFile("provider-fixture-",".tmp",context.getCacheDir());
        try{
            DocumentProviderFixture fixture=new DocumentProviderFixture(file);
            ProviderInfo info=new ProviderInfo();info.authority=DOCUMENT.getAuthority();
            fixture.attachInfo(context,info);
            ContentResolver resolver=ContentResolver.wrap(fixture);
            byte[] data=new byte[8193];data[0]=1;data[data.length-1]=2;
            write(resolver,data);
            fixture.truncate=true;
            try{write(resolver,data);throw new AssertionError("Truncated provider write accepted");}
            catch(IOException expected){if(file.length()!=1)throw expected;}
            fixture.truncate=false;fixture.revoked=true;
            try{write(resolver,data);throw new AssertionError("Revoked provider access accepted");}
            catch(SecurityException expected){/* The app reports an unsuccessful export. */}
            fixture.revoked=false;write(resolver,data);
        }finally{
            if(!file.delete())throw new IOException("Provider fixture cleanup");
        }
    }
}
