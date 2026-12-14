package io.github.mrjallas.cecvolume;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.*;
import android.widget.*;

public final class Main extends Activity {
    private static final int PAPER=0xfff4f7fc, SUB=0xffbac7d4, ACCENT=0xffa3e7d6, INK=0xff0d1a21;
    private TextView state,last,key,feedback;
    private Button start,stop,restore;
    private boolean busy;
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private GradientDrawable round(int color,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;
    }
    private LinearLayout row(boolean vertical){
        LinearLayout l=new LinearLayout(this);
        l.setOrientation(vertical?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
        return l;
    }
    private TextView label(LinearLayout parent,String s,int size,int color,int margin){
        TextView t=new TextView(this);t.setText(s);t.setTextColor(color);t.setTextSize(size);
        t.setIncludeFontPadding(false);t.setLineSpacing(dp(3),1f);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);
        p.topMargin=dp(margin);parent.addView(t,p);return t;
    }
    private void paint(Button b,boolean selected){
        b.setTextColor(selected?INK:PAPER);
        b.setBackground(round(selected?ACCENT:0xff283747,9));
    }
    private Button action(LinearLayout parent,String title,View.OnClickListener listener){
        Button b=new Button(this);b.setText(title);b.setTextSize(16);b.setAllCaps(false);
        b.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        b.setPadding(dp(20),0,dp(20),0);
        b.setOnClickListener(listener);b.setOnFocusChangeListener((v,focused)->paint(b,focused));
        paint(b,false);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,dp(46));
        p.rightMargin=dp(14);parent.addView(b,p);return b;
    }
    private void refresh(){
        boolean enabled=Boot.enabled(this);
        state.setText(enabled?"Início automático ativado":"Início automático desativado");
        state.setTextColor(enabled?ACCENT:SUB);
        last.setText(Boot.last(this));
        start.setText(enabled?"Verificar agora":"Ativar e testar");
        stop.setVisibility(enabled?View.VISIBLE:View.GONE);
    }
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);
        ScrollView sc=new ScrollView(this);
        sc.setFillViewport(true);
        sc.setBackgroundColor(0xff101922);
        LinearLayout page=row(true);
        page.setGravity(Gravity.CENTER_VERTICAL);
        page.setPadding(dp(64),dp(30),dp(64),dp(30));
        sc.addView(page);
        TextView top=label(page,"VOLUME SONY     /     STR-KM7000",14,ACCENT,0);
        top.setLetterSpacing(.12f);top.setTypeface(Typeface.DEFAULT_BOLD);
        label(page,"Entrada do receiver",30,PAPER,8).setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout input=row(false);
        input.setGravity(Gravity.CENTER_VERTICAL);
        input.setPadding(0,dp(12),0,0);
        page.addView(input);
        restore=action(input,"Voltar para TV",v->returnToTv());
        restore.setEnabled(false);
        feedback=label(input,"Se o Sony mostrar SAT, pressione OK aqui ou segure VOL− por 2 segundos e solte.",16,SUB,0);
        feedback.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1f));
        feedback.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        LinearLayout card=row(true);card.setBackground(round(0xff1b2836,14));
        card.setPadding(dp(22),dp(16),dp(22),dp(18));
        LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,-2);
        cp.topMargin=dp(17);page.addView(card,cp);
        state=label(card,"",19,PAPER,0);state.setTypeface(Typeface.DEFAULT_BOLD);
        last=label(card,"",16,SUB,6);
        label(page,"O app usa a depuração local para iniciar o controle de volume e pedir a entrada TV. A autorização dá acesso amplo ao Android. Aceite apenas se a identificação abaixo coincidir com a da janela da TV.",15,SUB,14);
        key=label(page,"Preparando identificação…",15,ACCENT,8);
        key.setTypeface(Typeface.MONOSPACE);
        LinearLayout buttons=row(false);buttons.setPadding(0,dp(20),0,dp(6));page.addView(buttons);
        start=action(buttons,"Ativar e testar",v->activate());
        start.setEnabled(false);
        stop=action(buttons,"Desativar início",v->{
            if(!busy){Boot.enable(this,false);refresh();start.requestFocus();}
        });
        action(buttons,"Fechar",v->finish());
        setContentView(sc);refresh();
        if(!LocalStart.compatible()){key.setText(Result.BUILD.text);return;}
        new Thread(()->{
            try{
                String fp=LocalIdentity.load(true).fingerprint();
                runOnUiThread(()->{
                    if(isDestroyed() || isFinishing())return;
                    key.setText(fp);start.setEnabled(true);restore.setEnabled(true);
                    (Boot.enabled(this)?restore:start).requestFocus();
                });
            }catch(Exception ex){runOnUiThread(()->key.setText(Result.KEY.text));}
        },"VolumeIdentity").start();
    }
    private void setBusy(boolean value){
        busy=value;
        for(Button b:new Button[]{restore,start,stop}){
            b.setEnabled(!value);
            b.setAlpha(value ? 0.55f : 1f);
        }
    }
    private void returnToTv(){
        if(busy)return;
        setBusy(true);
        feedback.setText("Pedindo a entrada TV ao Sony…");
        new Thread(()->{
            Result r=LocalStart.returnToTv(getApplicationContext());
            runOnUiThread(()->{
                if(isFinishing()||isDestroyed())return;
                setBusy(false);
                feedback.setText(r==Result.WAIT
                        ?"Pedido sem confirmação. Confira se o controle de volume está ativo e tente novamente."
                        :r.text);
                restore.requestFocus();
            });
        },"SonyReturn").start();
    }
    private void activate(){
        if(busy)return;
        setBusy(true);
        last.setText("Confira a identificação na TV. Para usar após reiniciar, autorize sempre este dispositivo quando o Android perguntar.");
        start.setText("Aguardando…");
        new Thread(()->{
            Result r=LocalStart.run(getApplicationContext(),true);
            runOnUiThread(()->{
                if(isFinishing()||isDestroyed())return;
                setBusy(false);
                if(r.ok())Boot.enable(this,true);
                Boot.save(this,r);refresh();start.requestFocus();
            });
        },"VolumeCheck").start();
    }
    @Override protected void onResume(){super.onResume();if(!busy && state!=null)refresh();}
}
