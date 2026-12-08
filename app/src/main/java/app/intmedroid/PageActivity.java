package app.intmedroid;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.pdf.PdfRenderer;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.widget.*;
import java.io.File;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;

public final class PageActivity extends Activity {
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private int page, total;
    private String title;
    private TextView heading;
    private Button previous, next;
    private ZoomImage image;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        title = getIntent().getStringExtra("title");
        page = state == null ? getIntent().getIntExtra("page",1) : state.getInt("page");
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setBackgroundColor(Color.BLACK);
        getWindow().setStatusBarColor(Color.BLACK);
        setContentView(body);
        LinearLayout bar = new LinearLayout(this);
        body.addView(bar);
        previous = new Button(this); previous.setText("Previous"); bar.addView(previous);
        next = new Button(this); next.setText("Next"); bar.addView(next);
        Button close = new Button(this); close.setText("Back"); bar.addView(close);
        close.setOnClickListener(v -> finish());
        previous.setOnClickListener(v -> { page--; render(); });
        next.setOnClickListener(v -> { page++; render(); });
        heading = new TextView(this); heading.setPadding(16,8,16,8); body.addView(heading);
        image = new ZoomImage(); body.addView(image,new LinearLayout.LayoutParams(-1,0,1));
        image.post(this::render);
    }

    private void render() {
        final int requested = page;
        heading.setText(title + " · preparing page " + requested);
        previous.setEnabled(false); next.setEnabled(false);
        worker.execute(() -> {
            try {
                String name = getIntent().getStringExtra("key"); if(name==null || !name.matches("[0-9a-f]{64}"))throw new java.io.IOException();
                File file = name.equals(Book.INCLUDED)?LocalFiles.copy(this,"harrison.pdf","harrison22-e3608e09.pdf"):new File(new File(new File(getFilesDir(),"books"),name),"book.pdf");
                try (ParcelFileDescriptor fd=ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY);
                     PdfRenderer doc=new PdfRenderer(fd);
                     PdfRenderer.Page sheet=doc.openPage(requested-1)) {
                    int pages = doc.getPageCount();
                    float factor=2400f/Math.max(sheet.getWidth(),sheet.getHeight());
                    Bitmap bmp=Bitmap.createBitmap(Math.max(1,(int)(sheet.getWidth()*factor)),
                        Math.max(1,(int)(sheet.getHeight()*factor)),Bitmap.Config.ARGB_8888);
                    bmp.eraseColor(Color.WHITE);
                    sheet.render(bmp,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                    runOnUiThread(() -> {
                        if(isDestroyed() || isFinishing()) { bmp.recycle(); return; }
                        total=pages; image.display(bmp);
                        heading.setText(title+" · page "+page+" of "+total+" · pinch to zoom");
                        previous.setEnabled(page>1); next.setEnabled(page<total);
                    });
                }
            } catch(Exception error) {
                runOnUiThread(() -> heading.setText("Could not open this page. Check available storage."));
            }
        });
    }
    @Override public void onSaveInstanceState(Bundle out) { super.onSaveInstanceState(out); out.putInt("page",page); }
    @Override public void onDestroy() { worker.shutdown(); super.onDestroy(); }

    private final class ZoomImage extends ImageView {
        final Matrix transform=new Matrix();
        final ScaleGestureDetector detector;
        float x,y,zoom=1;
        Bitmap current;
        ZoomImage() {
            super(PageActivity.this);
            setScaleType(ScaleType.MATRIX);
            detector=new ScaleGestureDetector(PageActivity.this,new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                @Override public boolean onScale(ScaleGestureDetector d) {
                    float nextZoom=Math.max(1,Math.min(6,zoom*d.getScaleFactor()));
                    transform.postScale(nextZoom/zoom,nextZoom/zoom,d.getFocusX(),d.getFocusY());
                    zoom=nextZoom; setImageMatrix(transform); return true;
                }
            });
        }
        void display(Bitmap bmp) {
            Bitmap old=current; current=bmp; setImageBitmap(bmp);
            float scale=Math.min((float)getWidth()/bmp.getWidth(),(float)getHeight()/bmp.getHeight());
            transform.setScale(scale,scale);
            transform.postTranslate((getWidth()-bmp.getWidth()*scale)/2,(getHeight()-bmp.getHeight()*scale)/2);
            setImageMatrix(transform); zoom=1;
            if(old!=null) old.recycle();
        }
        @Override public boolean onTouchEvent(MotionEvent e) {
            detector.onTouchEvent(e);
            if(e.getActionMasked()==MotionEvent.ACTION_MOVE && e.getPointerCount()==1 && zoom>1) {
                transform.postTranslate(e.getX()-x,e.getY()-y); setImageMatrix(transform);
            }
            x=e.getX(); y=e.getY(); return true;
        }
    }
}


