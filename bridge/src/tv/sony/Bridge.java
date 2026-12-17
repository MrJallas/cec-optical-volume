package tv.sony;
import java.io.*;
import java.nio.channels.*;
import android.os.SystemClock;
public final class Bridge {
    static final String BASE="/data/local/tmp/cec-optical-volume";
    static final File STOP=new File(BASE+".stop");
    static final File OWNER=new File(BASE+".active");
    static long now(){return SystemClock.elapsedRealtime();}
    static volatile boolean owns;
    static Audio tv;
    static synchronized void release() throws Exception {
        if(owns){tv.block(false); if(tv.blocked())throw new IOException("Falha ao liberar volume"); owns=false; OWNER.delete();}
    }
    static synchronized void take()throws Exception{
        if(owns){
            if(tv.blocked())return;
        }else{
            if(tv.blocked()||!OWNER.createNewFile())throw new IllegalStateException("Ajuste ocupado");
            owns=true;
        }
        tv.block(true);
        if(!tv.blocked())throw new IOException("A TV recusou");
    }
    static boolean running()throws IOException{
        try(RandomAccessFile f=new RandomAccessFile(BASE+".lock","rw");FileLock lock=f.getChannel().tryLock()){return lock==null;}
    }
    static final Recovery recovery=new Recovery();
    static String stage="";
    static void mark(String next){
        if(!stage.equals(next)){stage=next;android.util.Log.i("SonyVolume",next);}
    }
    static boolean open(long end){return now()<end&&!STOP.exists();}
    static boolean transition()throws Exception{
        boolean awake=tv.awake();
        long t=now();
        if(!recovery.observe(awake,t,t-SystemClock.uptimeMillis()))return false;
        mark(awake?"Retomando":"Repouso");
        return true;
    }
    static void pause(long end,long delay)throws InterruptedException{
        long until=Math.min(end,now()+delay);
        while(open(until))Thread.sleep(Math.min(250,Math.max(1,until-now())));
    }
    static void listen(Ports endpoint,long end)throws Exception{
        try(Remote keys=new Remote(endpoint); Hud hud=new Hud(); InputReturn input=new InputReturn()){
            if(!open(end)||transition()||!tv.optical()||!tv.cec()||!keys.connected())return;
            take();
            recovery.activated();
            keys.clear();
            Control ctl=new Control(tv,hud);
            mark("Ativo "+endpoint.label());
            if(!announced){hud.show(-1,"Controle ativo");announced=true;}
            long since=now(),check=since;
            int fails=0;
            while(open(end)&&keys.connected()){
                hud.tick();
                int k=keys.next(125);
                if(k!=0||now()>=check){
                    if(transition()||!tv.optical()||!tv.cec())break;
                    if(!tv.blocked()){
                        // The TCL may reset the flag as it changes source. Re-arm in place.
                        // The native handler could already have seen this key, so never replay it.
                        take();
                        keys.clear();
                        continue;
                    }
                    recovery.stable(now(),since);
                    check=now()+(recovery.resuming(now())?100:650);
                }
                if(!open(end)||!keys.connected())continue;
                if(k==Buttons.RETURN_TV){
                    input.run(true,hud,keys.taps);
                    continue;
                }
                if(k==0){
                    if(keys.taps.releaseCue(now()))hud.show(-1,"Solte para voltar à TV");
                    if(!keys.taps.pending()){
                        boolean manual=ReturnRequest.take();
                        if(manual || input.pending())input.run(manual,hud,keys.taps);
                    }
                    continue;
                }
                if(ctl.press(k,keys.taps))fails=0;
                else if(++fails>=3)throw new IOException("Sem resposta");
            }
        }finally{
            ReturnRequest.discard();
            if(!open(end)||!recovery.resuming(now())||!tv.optical())release();
        }
    }
    static boolean announced;
    // If the origin of mute is uncertain, wait for an explicit MUTE tap.
    // Activating the session can itself unmute the Sony. Never send a second toggle.
    static void waitMuted(Ports endpoint,long end)throws Exception{
        mark("Mudo preservado");
        try(Remote keys=new Remote(endpoint); Hud hud=new Hud()){
            keys.clear();
            long check=now()+2500;
            while(open(end)&&keys.connected()){
                hud.tick();
                int k=keys.next(175);
                if(transition()||!tv.optical()||tv.cec()||(!owns && tv.blocked()))return;
                if(owns && !recovery.resuming(now()))release();
                if(k==0&&now()<check)continue;
                Status s=Status.read();
                if(!s.canRequest()||!s.muted()||!open(end))return;
                check=now()+2500;
                if(k==Buttons.MUTE){request(end);return;}
                if(recovery.eligible(now(),s))return; // A later negotiation completed while waiting.
                if(k!=0)hud.show(-1,"Mudo · toque em Mudo");
            }
        }
    }
    static void request(long end)throws Exception{
        if(!open(end)||transition())return;
        recovery.requested(now());
        mark("Reconectando CEC");
        tv.reconnect(owns);
    }
    static boolean automaticRequest(Status before,long end)throws Exception{
        if(before.muted()){
            if(!recovery.eligible(now(),before) || !Boolean.FALSE.equals(tv.mediaMuted()))return false;
            if(!WakeMute.confirmed(before,System.currentTimeMillis(),recovery.sinceWake(now())))return false;
        }
        // Check again after reading the firmware event. A live session,
        // a different mute, a route change or a volume change cancels the request.
        Status latest=Status.read();
        if(!open(end)||transition()||!tv.optical()||tv.cec()||!latest.canRequest()||
                before.value!=latest.value)return false;
        if(before.muted()){
            if(!recovery.eligible(now(),latest) || !WakeMute.unchanged(before,latest,tv.mediaMuted()))return false;
            recovery.consumed(latest);
            mark("Mudo automático da TCL confirmado");
        }
        request(end);
        return true;
    }
    static long idle(String message,long delay)throws Exception{
        release();
        recovery.unavailable();
        mark(message);
        return delay;
    }
    static long nextRead;
    static boolean lastLive;
    static long step(long end)throws Exception{
        if(transition())nextRead=0;
        if(recovery.asleep())return idle("Repouso",250);
        // Both early take() paths can otherwise suppress the TV's own display-on unmute.
        // idle also releases a lock left over when Android suspended between polls.
        if(recovery.checkingMedia() && recovery.waitForMedia(now(),tv.mediaMuted())){
            nextRead=0;
            return idle("Aguardando áudio da TCL",120);
        }
        boolean warm=recovery.resuming(now());
        if(!warm && owns)release();
        if(!tv.optical()||(!owns && tv.blocked())){
            nextRead=0;
            return idle("Aguardando saída óptica",warm?150:1500);
        }
        // Keep native handling suppressed while the HDMI session is negotiating.
        // Check the cheap live flags often, but avoid running dumpsys on each poll.
        boolean live=tv.cec();
        if(warm && owns && now()<nextRead && lastLive==live){
            take();
            return 120;
        }
        Ports endpoint=Remote.find();
        if(endpoint==null)return idle("Aguardando controle",warm?220:1500);
        if(!open(end)||!tv.optical())return idle("Saída indisponível",180);
        if(warm && !owns){take();mark("Proteção óptica na retomada");}
        else if(warm)take();
        lastLive=live;
        nextRead=now()+850;
        if(recovery.settling(now()))return 150;
        Status s=Status.read();
        if(!open(end)||transition()||!tv.optical())return idle("Transição",150);
        if(!recovery.resuming(now()) && owns)release();
        Recovery.Action action=recovery.decide(now(),s,true,true,tv.cec());
        switch(action){
            case READY:
                nextRead=0;
                listen(endpoint,end);
                return 80;
            case REQUEST:
                if(!automaticRequest(s,end) && s.muted()){
                    recovery.unconfirmed(now(),s);
                    mark("Origem do mudo não confirmada");
                }
                return warm?120:850;
            case MUTED: waitMuted(endpoint,end);return 200;
            default:
                mark("Aguardando Sony e CEC");
                return warm?120:(s.canRequest()?1200:3200);
        }
    }
    static void run(int seconds) throws Exception{
        long end=seconds>0?now()+1000L*seconds:Long.MAX_VALUE;
        while(open(end)){
            long delay;
            try{
                delay=step(end);
            }catch(InterruptedException e){throw e;}
            catch(Exception e){
                release();
                nextRead=0;
                mark("Nova tentativa após "+e.getClass().getSimpleName());
                delay=3000;
            }
            pause(end,delay);
        }
    }
    public static void main(String[] args){
        int code=0;
        try {
            if(args.length!=1)throw new IllegalArgumentException("test|start|stop|state|recover|request-tv");
            if("stop".equals(args[0])){STOP.createNewFile();System.out.println("STOP");return;}
            tv=new Audio();
            if("request-tv".equals(args[0])){
                System.out.println(ReturnRequest.send()?"REQUESTED":"WAIT");return;
            }
            if("state".equals(args[0])){
                Ports inputs=Remote.find();
                String report=tv.state()+" owned="+OWNER.exists()+" remote="+(inputs!=null)+" running="+running()
                    +" inputs="+(inputs==null?"none":inputs.label());
                System.out.println(report);
                return;
            }
            try(RandomAccessFile f=new RandomAccessFile(BASE+".lock","rw");FileLock lock=f.getChannel().tryLock()){
                if(lock==null)throw new IOException("Já está em execução");
                if(OWNER.exists()){owns=true;release();}
                if("recover".equals(args[0])){System.out.println(tv.state());return;}
                if(!"test".equals(args[0])&&!"start".equals(args[0]))throw new IllegalArgumentException();
                if(STOP.exists()&&!STOP.delete())throw new IOException("Falha ao preparar");
                ReturnRequest.discard();
                Runtime.getRuntime().addShutdownHook(new Thread(()->{try{release();}catch(Exception ignored){}}));
                try{run("test".equals(args[0])?145:0);}finally{release();}
                System.out.println("END "+tv.state());
            }
        }catch(Throwable e){e.printStackTrace(System.out);code=1;}
        System.exit(code);
    }
}
