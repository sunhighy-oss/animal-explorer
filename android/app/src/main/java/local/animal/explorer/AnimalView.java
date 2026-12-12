package local.animal.explorer;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import java.io.InputStream;

/** Displays an actual bundled photograph. Missing media is never replaced by a drawing. */
public final class AnimalView extends View {
    private final Paint paint=new Paint(3);
    private Bitmap photo;
    private int index;
    private boolean ready;
    private boolean initialized;
    private boolean awaitingParent;
    private String assetPath;
    private final boolean thumbnail;
    public AnimalView(Context context) { this(context,false); }
    public AnimalView(Context context,boolean thumbnail) { super(context); this.thumbnail=thumbnail; }
    public void show(int value,boolean available) { show(value,available,"media/"+AnimalCatalog.IDS[value]+".jpg"); }
    public void show(int value,boolean available,String path) {
        show(value,available,path,false);
    }
    public void show(int value,boolean available,String path,boolean awaitingApproval) {
        awaitingApproval=!available && awaitingApproval;
        if(initialized && value==index && available==ready && path.equals(assetPath) && awaitingApproval==awaitingParent) return;
        assetPath=path;
        awaitingParent=awaitingApproval;
        initialized=true;
        index=value; ready=available;
        // Hardware Canvas may still reference the previous frame; let Android collect it safely.
        photo=null;
        if(available) {
            try(InputStream in=getContext().getAssets().open(assetPath)) {
                BitmapFactory.Options options=new BitmapFactory.Options(); options.inPreferredConfig=Bitmap.Config.RGB_565;
                options.inSampleSize=thumbnail?2:1;
                photo=BitmapFactory.decodeStream(in,null,options);
            } catch(Exception error) { photo=null; }
        }
        setContentDescription(AnimalCatalog.NAMES[index]+(photo!=null?"真实照片，点按认识名称":"，"+emptyLabel()));
        invalidate();
    }
    private String emptyLabel() {return ready?"图片暂不可用":awaitingParent?"待家长开放":"真实图片待补齐";}
    @Override protected void drawableStateChanged() {super.drawableStateChanged();invalidate();}
    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas); canvas.drawColor(Color.rgb(255,253,247));
        if(photo!=null) {
            float scale=Math.min(getWidth()/(float)photo.getWidth(),getHeight()/(float)photo.getHeight());
            float w=photo.getWidth()*scale,h=photo.getHeight()*scale;
            canvas.drawBitmap(photo,null,new RectF((getWidth()-w)/2,(getHeight()-h)/2,(getWidth()+w)/2,(getHeight()+h)/2),paint);
        } else {
            paint.setColor(Color.rgb(100,107,105)); paint.setTextSize(16*getResources().getDisplayMetrics().scaledDensity);
            paint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText(emptyLabel(),getWidth()/2f,getHeight()/2f,paint);
        }
        if(isEnabled() && (isPressed() || isFocused())) {
            paint.setColor(Color.rgb(35,108,94));paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(4*getResources().getDisplayMetrics().density);
            canvas.drawRect(2,2,getWidth()-2,getHeight()-2,paint);paint.setStyle(Paint.Style.FILL);
        }
    }
    @Override protected void onDetachedFromWindow() {
        super.onDetachedFromWindow(); photo=null; initialized=false;
    }
    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow(); if(ready && photo==null) show(index,true,assetPath);
    }
}
