package tv.sony;
import java.io.*;
import java.util.regex.*;
import java.util.concurrent.TimeUnit;
final class Status {
    static final Pattern REPORT=Pattern.compile("\\[R\\] time=(.{19}) message=<Report Audio Status> 50:7A:([0-9a-fA-F]{2})");
    final SatRoute route=new SatRoute();
    int value=-1;
    String signature="";
    boolean sony=false, active=false;
    private boolean enabled, audioEnabled, volumeEnabled, feature, sessionOff, tvOn;
    // Each OFF starts a new negotiation, including after a transient ON.
    // Never use a volume sample from a previous negotiation as the baseline.
    private boolean off, pendingMute, tclMute;
    String muteKey;
    private String modeOff,query,clean,firstMuted;
    private int baseline=-1;
    private void resetMute(boolean disconnected){
        off=disconnected;
        baseline=-1;
        modeOff=query=clean=firstMuted=muteKey=null;
        pendingMute=tclMute=false;
    }
    boolean handshake(){
        if(!mutedByTcl())return false;
        long start=SatRoute.stamp(modeOff), ask=SatRoute.stamp(query);
        long sample=SatRoute.stamp(clean),key=SatRoute.stamp(muteKey),reply=SatRoute.stamp(firstMuted);
        return start>=0 && ask>=start && sample>=ask && sample-ask<=2000 &&
               key>=sample && key-sample<=1000 && key-start<=6000 && reply>=key && reply-key<=2000;
    }
    static Status read() throws Exception {
        Process p=new ProcessBuilder("/system/bin/dumpsys","-t","2","hdmi_control").start();
        try(BufferedReader r=new BufferedReader(new InputStreamReader(p.getInputStream()))){
            Status s=new Status();
            for(String line;(line=r.readLine())!=null;)s.parse(line);
            if(!p.waitFor(1,TimeUnit.SECONDS)||p.exitValue()!=0)throw new IOException("Leitura CEC indisponível");
            return s;
        } finally {p.destroy();}
    }
    void parse(String line){
        route.parse(line);
        if(line.contains("logical_address: 0x05 ")&&line.contains("vendor_id: 524358 display_name: AV AMP power_status: 0 "))sony=true;
        if(line.contains("mSystemAudioActivated: true"))active=true;
        if(line.contains("mSystemAudioActivated: false"))sessionOff=true;
        if(line.trim().equals("mPowerStatus: 0"))tvOn=true;
        if(line.contains("hdmi_cec_enabled (int): 1 "))enabled=true;
        if(line.contains("system_audio_control (int): 1 "))audioEnabled=true;
        if(line.contains("volume_control_enabled (int): 1 "))volumeEnabled=true;
        if(line.contains("mSystemAudioControlFeatureEnabled: true"))feature=true;
        // This firmware can mute the amp itself during its wake handshake.
        if(line.contains("[S]") && line.contains("message=<Standby> 0F:36")){
            resetMute(false);
            signature="";value=-1;
        }
        if(line.contains("[R]") && line.contains("message=<Set System Audio Mode> 5F:72:00")){
            resetMute(true);
            modeOff=line.trim();
        }
        if(line.contains("[R]") && (line.contains("message=<Set System Audio Mode> 5F:72:01") ||
                line.contains("message=<Set System Audio Mode> 50:72:01"))){
            resetMute(false);
        }
        if(off && !pendingMute && !tclMute && line.contains("[S]") &&
                line.contains("message=<Give Audio Status> 05:71 (ACK)")){
            query=line.trim();
            baseline=-1;
        }
        if(line.contains("[S]") && line.contains("message=<User Control Pressed> 05:44")){
            pendingMute=off && baseline>=0 && baseline<=100 &&
                    line.trim().endsWith("<Keycode type = Volume mute> (ACK)");
            muteKey=pendingMute?line.trim():null;
            baseline=-1;
            tclMute=false;
        }
        if(!line.contains("Report Audio Status"))return;
        Matcher m=REPORT.matcher(line);
        if(m.find()){
            int next=Integer.parseInt(m.group(2),16);
            if(next!=value){
                tclMute=pendingMute && next==(value|128);
                firstMuted=tclMute?line.trim():null;
            }
            if(off && next<=100)clean=line.trim();
            baseline=next;
            pendingMute=false;
            signature=m.group(0);value=next;
        }
    }
    boolean ready(){return sony&&active;}
    boolean enabled(){return tvOn && enabled && audioEnabled && volumeEnabled && feature;}
    boolean canRequest(){return enabled() && sony && !active && sessionOff;}
    boolean muted(){return value>=0 && (value&128)!=0;}
    boolean mutedByTcl(){return muted() && tclMute;}
}
