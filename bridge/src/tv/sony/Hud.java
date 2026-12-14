package tv.sony;
import android.graphics.*;
import android.view.Surface;
import android.view.SurfaceControl;

// Non-interactive, transient surface. No access to the picture underneath.
final class Hud implements AutoCloseable {
    final SurfaceControl layer;
    final Surface surface;
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final int W=492,H=110;
    long hideAt;
    boolean showing;
    Hud() throws Exception{
        if(Typeface.DEFAULT==null) Typeface.class.getMethod("loadPreinstalledSystemFontMap").invoke(null);
        SurfaceControl.Builder b=new SurfaceControl.Builder().setName("Sony Volume").setFormat(PixelFormat.TRANSLUCENT).setBufferSize(W,H);
        layer=b.build();
        surface=Surface.class.getConstructor(SurfaceControl.class).newInstance(layer);
    }
    private void visible(boolean show) throws Exception {
        try(SurfaceControl.Transaction t=new SurfaceControl.Transaction()){
            if(show){t.setPosition(layer,(1920-W)/2f,899f).setLayer(layer,950000).setVisibility(layer,true);}
            else t.setVisibility(layer,false);
            t.apply();
            showing=show;
        }
    }
    void label(Canvas c,String text,int size,int color,float x,float y,Paint.Align align) {
        p.setTextAlign(align);p.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));p.setTextSize(size);p.setColor(color);
        c.drawText(text,x,y,p);
    }
    void show(int value,String fallback)throws Exception{
        boolean muted=value>=0 && (value&128)!=0;
        int n=SonyScale.panel(value);
        boolean valid=n>=0;
        Canvas c=surface.lockCanvas(null);
        try{
            c.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR);
            p.setColor(0xf21b202b); c.drawRoundRect(1,1,W-1,H-1,28,28,p);
            p.setColor(0xffa3e0d1);c.drawRoundRect(28,34,35,50,3,3,p);c.drawRoundRect(40,25,47,59,3,3,p);c.drawRoundRect(52,31,59,53,3,3,p);
            label(c,"Sony",29,Color.WHITE,78,52,Paint.Align.LEFT);
            label(c,valid?(muted?"Mudo":String.valueOf(n)):fallback,valid?32:22,valid?0xffb6eddd:0xffd7dbe6,W-30,52,Paint.Align.RIGHT);
            p.setColor(0xff414959); c.drawRoundRect(29,76,W-29,85,5,5,p);
            if(valid&&!muted&&n>0){p.setColor(0xffa3e0d1);c.drawRoundRect(29,76,29+(W-58)*n/(float)SonyScale.TOP,85,5,5,p);}
        }finally{surface.unlockCanvasAndPost(c);}
        visible(true);hideAt=android.os.SystemClock.elapsedRealtime()+1650;
    }
    void hide()throws Exception{if(showing)visible(false);}
    void tick() throws Exception {if(showing&&android.os.SystemClock.elapsedRealtime()>=hideAt)visible(false);}
    public void close() {try{visible(false);}catch(Exception ignored){}surface.release();layer.release();}
}
