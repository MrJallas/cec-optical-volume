package tv.sony;

import static tv.sony.SatRoute.Action;

/** The sampler only reads. The existing foreground key loop serializes all CEC writes. */
final class InputReturn implements AutoCloseable {
    private static final SatRoute.Guard guard=new SatRoute.Guard();
    private final Thread monitor;
    private volatile boolean candidate, closed;
    InputReturn(){
        monitor=new Thread(this::watch,"sony-input");
        monitor.setDaemon(true);
        monitor.start();
    }
    private void watch(){
        while(!closed){
            try{
                Thread.sleep(Bridge.recovery.resuming(Bridge.now())?1000:2400);
                if(closed || Bridge.STOP.exists())return;
                if(!Bridge.owns)continue;
                if(!Bridge.tv.optical() || !Bridge.tv.cec())continue;
                Status sample=Status.read();
                if(sample.route.recent(System.currentTimeMillis())!=null)candidate=true;
            }catch(InterruptedException stop){return;}
            catch(Exception unavailable){/* Leave the volume controls running. */}
        }
    }
    public void close(){closed=true;monitor.interrupt();}
    boolean pending(){return candidate;}
    private static boolean safe()throws Exception{
        return Bridge.owns && !Bridge.STOP.exists() && Bridge.tv.optical() && Bridge.tv.cec() && Bridge.tv.blocked();
    }
    void run(boolean manual,Hud hud,Taps taps)throws Exception{
        candidate=false;
        if(closed || !safe())return;
        try {
            Status before=Status.read();
            Action cmd=guard.choose(before,manual,Bridge.now(),System.currentTimeMillis());
            if(cmd==Action.NONE){
                if(manual)hud.show(-1,before.muted()?"Sony em mudo":"TV indisponível");
                return;
            }
            if(!safe() || closed || (!manual && taps.pending()))return;
            Audio.Send result=Bridge.tv.returnToTv(cmd);
            // A source race before sending can be reconsidered. An ambiguous timeout cannot.
            if(result!=Audio.Send.SKIPPED)guard.sent(before,Bridge.now(),manual);
            boolean transmitted=false;
            if(result==Audio.Send.SENT){
                Thread.sleep(220);
                Status after=Status.read();
                transmitted=after.ready() && after.route.transmitted(cmd,before.route);
            }
            android.util.Log.i("SonyVolume","Entrada "+(manual?"manual ":"automática ")+cmd+
                    (transmitted?" enviada":" sem confirmação CEC"));
            if(!closed && safe())hud.show(-1,transmitted?"Entrada TV solicitada":"Confira a entrada");
        }catch(InterruptedException stop){throw stop;}
        catch(Exception unavailable){
            android.util.Log.i("SonyVolume","Entrada indisponível "+unavailable.getClass().getSimpleName());
            if(manual && !closed)hud.show(-1,"Confira a entrada");
        }
    }
}
