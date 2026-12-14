// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;
import java.io.File;
import java.io.FileOutputStream;

/** Android-only round trip. No production application, resources, permissions or accounts. */
public final class PdfSmoke extends android.app.Instrumentation {
    private void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }

    private boolean ink(Bitmap image, int x0, int y0, int x1, int y1) {
        for (int y=y0; y<y1; y++)
            for (int x=x0; x<x1; x++)
                if (Color.red(image.getPixel(x,y)) < 100) return true;
        return false;
    }

    private int verify(String body, boolean rtl) throws Exception {
        byte[] pdf = AuditPdf.render(null, "Sample", "Chart", body,
                new String[]{"A","B"}, new int[]{1,2}, rtl);
        File file = new File(getTargetContext().getCacheDir(), "test-report.pdf");
        try (FileOutputStream stream = new FileOutputStream(file)) { stream.write(pdf); }
        try (PdfRenderer reader = new PdfRenderer(ParcelFileDescriptor.open(
                file, ParcelFileDescriptor.MODE_READ_ONLY))) {
            int pages = reader.getPageCount();
            check(pages > 1, "expected pagination");
            for (int i=0; i<pages; i++) {
                try (PdfRenderer.Page page = reader.openPage(i)) {
                    check(page.getWidth()==595 && page.getHeight()==842, "A4");
                    Bitmap image = Bitmap.createBitmap(595,842,Bitmap.Config.ARGB_8888);
                    image.eraseColor(Color.WHITE);
                    page.render(image,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                    check(ink(image,40,806,95,825) && ink(image,530,806,556,825), "footer");
                    check(ink(image,40,i==0?225:112,555,788), "missing body on page "+i);
                    if (i==0) {
                        int y=125, left=rtl?115:335, right=rtl?260:480;
                        while (y<170 && !ink(image,rtl?right:left,y, (rtl?right:left)+1,y+1)) y++;
                        check(y<170, "missing half bar");
                        check(ink(image,left,y,left+1,y+1)!=rtl &&
                              ink(image,right,y,right+1,y+1)==rtl, "wrong half bar");
                        check(ink(image,left,y+26,left+1,y+27) &&
                              ink(image,right,y+26,right+1,y+27), "missing full bar");
                    }
                    image.recycle();
                }
            }
            return pages;
        } finally { file.delete(); }
    }

    @Override public void onCreate(android.os.Bundle args) {
        super.onCreate(args);
        start();
    }

    @Override public void onStart() {
        android.os.Bundle result = new android.os.Bundle();
        try {
            runChecks();
            result.putString("result", "PDF_SMOKE_OK");
            finish(-1, result);
        } catch (Throwable failure) {
            result.putString("failure", android.util.Log.getStackTraceString(failure));
            finish(0, result);
        }
    }

    private void runChecks() throws Exception {
        for (boolean rtl : new boolean[]{false,true}) {
            StringBuilder sample = new StringBuilder();
            for (int i=0;i<101;i++) sample.append(rtl?"مثال":"Sample").append(i).append('\n');
            String body = sample.toString();
            int pages = verify(body,rtl);
            check(pages==verify(body.replace("\n","\r\n"),rtl), "CRLF");
            check(pages==verify(body.replace('\n','\r'),rtl), "CR");
            check(pages==verify(body.trim(),rtl), "no final newline");
            check(pages==verify(body+new String(new char[100]).replace('\0','\n'),rtl), "blank tail");
            android.os.Bundle progress = new android.os.Bundle();
            progress.putString("verified", "rtl="+rtl+" pages="+pages+" variants=5");
            sendStatus(1, progress);
        }

    }
}
