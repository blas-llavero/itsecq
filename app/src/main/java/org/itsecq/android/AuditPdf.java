// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

import android.graphics.*;
import android.graphics.pdf.PdfDocument;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextDirectionHeuristics;
import java.io.*;

/** Local A4 PDF, paginated at laid-out line boundaries, with platform font fallback. */
final class AuditPdf {
    static final int MAX_CHARS=500000,MAX_PAGES=250;
    private static final int W=595,H=842,M=40,BODY_TOP=112,BODY_BOTTOM=788;
    private static final int BLUE=Color.rgb(0,104,145),INK=Color.rgb(24,38,53);
    static byte[] render(Bitmap logo,String title,String chartTitle,String report,String[] labels,int[] counts,boolean rtl)throws IOException{
        if(report.length()>MAX_CHARS||labels.length!=counts.length)throw new IOException("Report limit");
        TextPaint body=new TextPaint(Paint.ANTI_ALIAS_FLAG);body.setTextSize(10.5f);body.setColor(INK);
        Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        PdfDocument doc=new PdfDocument();PdfDocument.Page page=null;
        try(ByteArrayOutputStream out=new ByteArrayOutputStream()){
            int number=1;
            page=doc.startPage(new PdfDocument.PageInfo.Builder(W,H,number).create());
            Canvas canvas=page.getCanvas();
            chrome(canvas,paint,logo,title,number,rtl);
            int y=BODY_TOP;
            if(labels.length>0){
                TextPaint heading=new TextPaint(Paint.ANTI_ALIAS_FLAG);heading.setColor(INK);heading.setTextSize(12);heading.setTypeface(Typeface.DEFAULT_BOLD);
                StaticLayout chartHeading=StaticLayout.Builder.obtain(chartTitle,0,chartTitle.length(),heading,W-2*M).setTextDirection(rtl?TextDirectionHeuristics.FIRSTSTRONG_RTL:TextDirectionHeuristics.FIRSTSTRONG_LTR).build();
                canvas.save();canvas.translate(M,y);chartHeading.draw(canvas);canvas.restore();y+=chartHeading.getHeight()+12;
                int max=1;for(int n:counts)max=Math.max(max,n);
                TextPaint label=new TextPaint(Paint.ANTI_ALIAS_FLAG);label.setTextSize(10);label.setColor(INK);
                // Mirror the whole row, not just the text direction of each label.
                int labelWidth=255,barW=195;
                int labelX=rtl?W-M-labelWidth:M;
                int barX=rtl?labelX-15-barW:labelX+labelWidth+15;
                int countX=rtl?barX-8:barX+barW+8;
                paint.setTextAlign(rtl?Paint.Align.RIGHT:Paint.Align.LEFT);
                for(int i=0;i<labels.length;i++){
                    StaticLayout layout=StaticLayout.Builder.obtain(labels[i],0,labels[i].length(),label,labelWidth)
                        .setTextDirection(rtl?TextDirectionHeuristics.FIRSTSTRONG_RTL:TextDirectionHeuristics.FIRSTSTRONG_LTR).build();
                    if(layout.getHeight()>50)throw new IOException("Chart label limit");
                    canvas.save();canvas.translate(labelX,y);layout.draw(canvas);canvas.restore();
                    int barY=y+3;
                    float fill=(float)barW*counts[i]/max;
                    paint.setColor(Color.rgb(226,234,240));canvas.drawRect(barX,barY,barX+barW,barY+12,paint);
                    paint.setColor(BLUE);canvas.drawRect(rtl?barX+barW-fill:barX,barY,rtl?barX+barW:barX+fill,barY+12,paint);
                    paint.setColor(INK);paint.setTextSize(10);canvas.drawText(Integer.toString(counts[i]),countX,barY+10,paint);
                    y+=Math.max(26,layout.getHeight()+6);
                }
                paint.setTextAlign(Paint.Align.LEFT);
                y+=20;
            }
            // Break into paragraphs to bound layout memory; retain internal blank lines but avoid a trailing empty page.
            // Treat pasted CRLF as one break and standalone CR as a break, just like LF.
            for(String paragraph:report.split("\\r\\n|[\\r\\n]")){
                if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                String value=paragraph.isEmpty()?" ":paragraph;
                StaticLayout layout=StaticLayout.Builder.obtain(value,0,value.length(),body,W-2*M)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL).setIncludePad(true)
                    .setTextDirection(rtl?TextDirectionHeuristics.FIRSTSTRONG_RTL:TextDirectionHeuristics.FIRSTSTRONG_LTR).build();
                int line=0;
                while(line<layout.getLineCount()){
                    int firstY=layout.getLineTop(line),end=line;
                    while(end<layout.getLineCount()&&layout.getLineBottom(end)-firstY<=BODY_BOTTOM-y)end++;
                    if(end==line){
                        doc.finishPage(page);page=null;if(++number>MAX_PAGES)throw new IOException("Page limit");
                        page=doc.startPage(new PdfDocument.PageInfo.Builder(W,H,number).create());canvas=page.getCanvas();
                        chrome(canvas,paint,logo,title,number,rtl);y=BODY_TOP;
                        if(layout.getLineBottom(line)-firstY>BODY_BOTTOM-y)throw new IOException("Line limit");
                        continue;
                    }
                    int height=layout.getLineBottom(end-1)-firstY;
                    canvas.save();canvas.clipRect(M,y,W-M,y+height);
                    canvas.translate(M,y-firstY);layout.draw(canvas);canvas.restore();
                    y+=height;line=end;
                }
            }
            doc.finishPage(page);page=null;doc.writeTo(out);
            if(out.size()>24*1024*1024)throw new IOException("PDF size limit");
            return out.toByteArray();
        }finally{try{if(page!=null)doc.finishPage(page);}finally{doc.close();}}
    }
    private static void chrome(Canvas c,Paint p,Bitmap logo,String title,int page,boolean rtl){
        c.drawColor(Color.WHITE);
        if(logo!=null)c.drawBitmap(logo,null,new RectF(M,14,M+80,94),p);
        TextPaint tp=new TextPaint(Paint.ANTI_ALIAS_FLAG);tp.setColor(INK);tp.setTextSize(16);tp.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));
        StaticLayout layout=StaticLayout.Builder.obtain(title,0,title.length(),tp,W-2*M-96)
            .setTextDirection(rtl?TextDirectionHeuristics.FIRSTSTRONG_RTL:TextDirectionHeuristics.FIRSTSTRONG_LTR).build();
        c.save();c.translate(M+96,34);layout.draw(c);c.restore();
        p.setColor(BLUE);c.drawRect(M,96,W-M,98,p);
        p.setColor(Color.rgb(110,125,140));p.setStrokeWidth(0.5f);c.drawLine(M,804,W-M,804,p);
        p.setColor(INK);p.setTextSize(10);p.setTextAlign(Paint.Align.LEFT);c.drawText("ITSECQ",M,819,p);
        p.setTextAlign(Paint.Align.RIGHT);c.drawText(Integer.toString(page),W-M,819,p);p.setTextAlign(Paint.Align.LEFT);
    }
}
