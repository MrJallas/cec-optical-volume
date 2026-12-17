package tv.sony;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** An acknowledged MUTE key alone does not identify the sender's intent. */
final class WakeMute {
    private static final Pattern START=Pattern.compile(
        "\"className\":\"TclMuteControlAction\",\"pid\":[0-9]+,\"uid\":1000,"+
        "\"timeStamp\":([0-9]{13}),\"interfaceName\":\"start\"");

    static boolean matches(String line,long key,long now,long sinceWake){
        if(key<0 || sinceWake<0 || sinceWake>=90000 ||
                !line.contains("\"packageName\":\"com.android.server.hdmi\""))return false;
        Matcher m=START.matcher(line);
        if(!m.find())return false;
        long started=Long.parseLong(m.group(1)), age=now-started;
        // dumpsys has whole seconds, the firmware event has milliseconds.
        // Allow 20 ms across the second boundary and 1 s to notice wake.
        return started>=key-20 && started<key+1020 && age>=0 && age<=45000 &&
                age<=sinceWake+1000 && sinceWake-age<=25000;
    }

    // Only run for a possible automatic mute. Restrict the read to the
    // system UID, this one TCL tag and the start event. Never persist logs.
    static boolean confirmed(Status s,long wallTime,long sinceWake)throws InterruptedException{
        long key=SatRoute.stamp(s.muteKey);
        if(key<0 || !s.handshake() || wallTime-key<0 || wallTime-key>47000)return false;
        Process p=null;
        try{
            p=new ProcessBuilder("/system/bin/logcat","-d","-T",(key/1000-1)+".000","-b","main","-b","system",
                    "--uid=1000","-v","raw","-e","TclMuteControlAction.*\"start\"",
                    "-s","TclHdmiDfx:D").start();
            if(!p.waitFor(1600,TimeUnit.MILLISECONDS) || p.exitValue()!=0)return false;
            try(BufferedReader r=new BufferedReader(new InputStreamReader(p.getInputStream()))){
                for(String line;(line=r.readLine())!=null;){
                    if(matches(line,key,wallTime,sinceWake))return true;
                }
            }
        }catch(IOException | SecurityException ignored){/* Preserve an unconfirmed mute. */}
        finally{if(p!=null)p.destroyForcibly();}
        return false;
    }

    static boolean unchanged(Status before,Status after,Boolean mediaMuted){
        return Boolean.FALSE.equals(mediaMuted) && before.handshake() && after.canRequest() &&
            after.handshake() && before.value==after.value &&
            before.muteKey!=null && before.muteKey.equals(after.muteKey);
    }
}
