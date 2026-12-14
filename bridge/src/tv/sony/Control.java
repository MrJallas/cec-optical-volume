package tv.sony;
import android.os.SystemClock;
final class Control {
    final Audio tv;
    final Hud hud;
    Control(Audio tv,Hud hud){this.tv=tv;this.hud=hud;}
    private void pulse(int key)throws Exception {
        if(!tv.optical()||!tv.cec()||!tv.blocked()||Bridge.STOP.exists())throw new IllegalStateException("Rota alterada");
        try{tv.key(key,true);Thread.sleep(70);}
        finally{tv.key(key,false);}
    }
    private Status readAfter(Status before) throws Exception {
        long then=SystemClock.elapsedRealtime();
        Thread.sleep(120);
        Status after=Status.read();
        if(!after.ready())throw new IllegalStateException("Sem CEC");
        if(after.signature.equals(before.signature)&&SystemClock.elapsedRealtime()-then<270){
            Thread.sleep(80);
            after=Status.read();
            if(!after.ready())throw new IllegalStateException("Sem CEC");
        }
        return after;
    }
    boolean press(int key,Taps taps) throws Exception{
        if(Bridge.STOP.exists())return false;
        Status before=Status.read();
        if(!before.ready())throw new IllegalStateException("Sem CEC");
        long start=SystemClock.elapsedRealtime();
        pulse(key);
        Status after=readAfter(before);
        // An idle Sony sometimes only wakes its panel. No repeated command if
        // it already sent a volume report, another tap arrived or the read is late.
        if(Buttons.canRetry(before.value,key,after.signature.equals(before.signature),taps.pending(),SystemClock.elapsedRealtime()-start)){
            pulse(key);
            after=readAfter(before);
        }
        boolean fresh=!before.signature.equals(after.signature)&&after.ready();
        if(!fresh) {
            Thread.sleep(130);
            after=Status.read();
            fresh=!before.signature.equals(after.signature)&&after.ready();
        }
        if(fresh&&SonyScale.panel(after.value)>=0){
            hud.show(after.value,"");
            return true;
        }
        hud.show(-1,"Sem confirmação");
        return false;
    }
}
