package tv.sony;
import android.os.IBinder;
import android.os.Looper;
import android.os.Build;
public final class Audio {
    static final int SPDIF=0x80000;
    final Class<?> tcl=Class.forName("android.media.TclAudioManager");
    final Class<?> hdmi=Class.forName("android.hardware.hdmi.IHdmiControlService");
    final Class<?> audio=Class.forName("android.media.AudioSystem");
    final Object manager, service, power;
    final java.lang.reflect.Method interactive;
    public Audio() throws Exception {
        if(!Build.DEVICE.equals("G15")|| !Build.PRODUCT.equals("G15_4K_GB")||Build.VERSION.SDK_INT!=34) throw new IllegalStateException("Firmware incompatible");
        if(Looper.myLooper()==null) Looper.prepareMainLooper();
        String fw=(String)Class.forName("android.os.SystemProperties").getMethod("get",String.class).invoke(null,"ro.software.version_id");
        if(!"V8-0016T01-LF1V048".equals(fw))throw new IllegalStateException("Verificar nova versão da TCL");
        manager=tcl.getMethod("getInstance").invoke(null);
        Object binder=Class.forName("android.os.ServiceManager").getMethod("getService",String.class).invoke(null,"hdmi_control");
        service=Class.forName(hdmi.getName()+"$Stub").getMethod("asInterface",IBinder.class).invoke(null,binder);
        Object pb=Class.forName("android.os.ServiceManager").getMethod("getService",String.class).invoke(null,"power");
        power=Class.forName("android.os.IPowerManager$Stub").getMethod("asInterface",IBinder.class).invoke(null,pb);
        interactive=Class.forName("android.os.IPowerManager").getMethod("isInteractive");
    }
    boolean awake() throws Exception {return (Boolean)interactive.invoke(power);}
    boolean optical() throws Exception {return awake() && focus()==SPDIF;}
    // TCL restores the Android media stream independently of the Sony's CEC mute.
    // A failed read is not evidence that either stream is muted.
    Boolean mediaMuted() {
        try {
            Class<?> api=Class.forName("android.media.IAudioService");
            Object binder=Class.forName("android.os.ServiceManager")
                .getMethod("getService",String.class).invoke(null,"audio");
            Object audioService=Class.forName(api.getName()+"$Stub")
                .getMethod("asInterface",IBinder.class).invoke(null,binder);
            return (Boolean)api.getMethod("isStreamMute",int.class)
                .invoke(audioService,android.media.AudioManager.STREAM_MUSIC);
        } catch(ReflectiveOperationException | RuntimeException e) {return null;}
    }
    // Request only the live session. Never change preferences, send keys or toggle CEC here.
    void reconnect(boolean ownBlock) throws Exception {
        if(!optical() || cec() || (!ownBlock && blocked()) || Bridge.STOP.exists())return;
        Process p=new ProcessBuilder("/system/bin/cmd","hdmi_control","setsam","on")
                .redirectErrorStream(true).start();
        try {
            if(!p.waitFor(4,java.util.concurrent.TimeUnit.SECONDS))p.destroyForcibly();
        } finally {p.destroy();}
        // A successful command is not confirmation. Bridge checks the live HDMI state again.
    }
    enum Send { SKIPPED, SENT, UNCERTAIN }
    Send returnToTv(SatRoute.Action cmd)throws Exception{
        if(!optical() || !cec() || !blocked() || Bridge.STOP.exists())return Send.SKIPPED;
        // Ask the exact same control service as in the two physical tests.
        // Recheck the CEC source immediately before the request to avoid an HDMI race.
        Object info=hdmi.getMethod("getActiveSource").invoke(service);
        if(info==null)return Send.SKIPPED;
        int address=(int)info.getClass().getMethod("getPhysicalAddress").invoke(info);
        int id=(int)info.getClass().getMethod("getLogicalAddress").invoke(info);
        ProcessBuilder command;
        if(cmd==SatRoute.Action.ANNOUNCE_TV && address==0x1000 && id==4)
            command=new ProcessBuilder("/system/bin/cmd","hdmi_control","deviceselect","0");
        else if(cmd==SatRoute.Action.REQUEST_AUDIO && address==0 && id==0)
            command=new ProcessBuilder("/system/bin/cmd","hdmi_control","setsam","on");
        else return Send.SKIPPED;
        Process p=command.redirectErrorStream(true).start();
        try{return p.waitFor(3,java.util.concurrent.TimeUnit.SECONDS) && p.exitValue()==0 ? Send.SENT : Send.UNCERTAIN;}
        finally{if(p.isAlive())p.destroyForcibly();}
    }
    int route() throws Exception {return (Integer)audio.getMethod("getDevicesForStream",int.class).invoke(null,3);}
    boolean cec() throws Exception {return (Boolean)hdmi.getMethod("getSystemAudioMode").invoke(service);}
    boolean blocked() throws Exception {return (Boolean)tcl.getMethod("isVolumeAdjustmentDisabled").invoke(manager);}
    void block(boolean dis) throws Exception {tcl.getMethod("setVolumeAdjustmentDisabled",boolean.class).invoke(manager,dis);}
    int focus() throws Exception {return (Integer)tcl.getMethod("getVolumeFocusDevice").invoke(manager);}
    String state() throws Exception {return "v=10 awake="+awake()+" route="+route()+" focus="+focus()+" cec="+cec()+" blocked="+blocked()+" mediaMuted="+mediaMuted();}
    void key(int code,boolean down) throws Exception {
        if(code!=24 && code!=25 && code!=164)throw new IllegalArgumentException();
        hdmi.getMethod("sendVolumeKeyEvent",int.class,int.class,boolean.class).invoke(service,0,code,down);
    }
}
