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
    private boolean standby, offAtWake, pendingMute, tclMute;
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
            standby=true;
            offAtWake=pendingMute=tclMute=false;
            signature="";value=-1;
        }
        if(standby && line.contains("[R]") && line.contains("message=<Set System Audio Mode> 5F:72:00"))offAtWake=true;
        if(line.contains("[R]") && line.contains("message=<Set System Audio Mode> 5F:72:01")){
            standby=offAtWake=pendingMute=tclMute=false;
        }
        if(line.contains("[S]") && line.contains("message=<User Control Pressed> 05:44")){
            pendingMute=offAtWake && value>=0 && value<=100 && line.contains("Keycode type = Volume mute> (ACK)");
            tclMute=false;
        }
        if(!line.contains("Report Audio Status"))return;
        Matcher m=REPORT.matcher(line);
        if(m.find()){
            int next=Integer.parseInt(m.group(2),16);
            if(next!=value)tclMute=pendingMute && next==(value|128);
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
