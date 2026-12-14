package tv.sony;
import java.time.*;
import java.time.format.*;

/** Only for the observed PS5/AV AMP address collision on this TCL. */
final class SatRoute {
    enum Action { NONE, ANNOUNCE_TV, REQUEST_AUDIO }
    private static final DateTimeFormatter TIME=DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss");
    private boolean tv, ps5, consoleHere, ampHere, soundOn;
    private String sat, console, selection, announcement, request;
    private void clear(){sat=console=selection=null;}
    private static long stamp(String event){
        if(event==null || event.length()<29 ||
                (!event.startsWith("[R] time=") && !event.startsWith("[S] time=")))return -1;
        try{
            return LocalDateTime.parse(event.substring(9,28),TIME).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        }catch(DateTimeException invalid){return -1;}
    }
    private void received(String wire,String event){
        if(wire.startsWith("<Routing Change> 5F:80:") || wire.startsWith("<Routing Information> 5F:81:")){
            if(wire.equals("<Routing Change> 5F:80:10:00:11:00") ||
               wire.equals("<Routing Information> 5F:81:11:00"))sat=event;
            else clear();
        }else if(wire.equals("<Text View On> 40:0D")){
            selection=event;
        }else if(wire.equals("<Active Source> 4F:82:10:00")){
            // A lone or repeated Active Source is not evidence of a switch.
            long arm=stamp(selection), now=stamp(event);
            if(arm>=0 && now>=arm && now-arm<=5000)console=event;
            selection=null;
        }else if(wire.startsWith("<Active Source> ") || wire.startsWith("<Standby> ") ||
                 wire.equals("<Set System Audio Mode> 5F:72:00"))clear();
    }
    private void sentByTcl(String wire,String event){
        if(wire.equals("<Active Source> 0F:82:00:00 (ACK)")){announcement=event;clear();}
        else if(wire.equals("<System Audio Mode Request> 05:70:00:00 (ACK)")){request=event;clear();}
        else if(wire.equals("<System Audio Mode Request> 05:70:10:00 (ACK)")){
            // Wake can negotiate directly with 1.0.0.0 without any SAT routing packet.
            console=event;
        }else if(wire.equals("<Set Stream Path> 0F:86:10:00 (ACK)"))selection=event;
        else if(wire.startsWith("<Standby> ") || wire.startsWith("<Routing Change> 0F:80:") ||
                wire.startsWith("<Set Stream Path> ") || wire.startsWith("<System Audio Mode Request> ") ||
                wire.startsWith("<Feature Abort> 04:00:0D:") || wire.startsWith("<Report Power Status> 04:90:01"))clear();
    }
    void parse(String line){
        if(line.contains("mActiveSource: ")){
            tv=line.trim().equals("mActiveSource: (0x00, 0x0000)");
            ps5=line.trim().equals("mActiveSource: (0x04, 0x1000)");
        }
        if(line.contains("vendor_id: 524358 ") && line.contains("physical_address: 0x1000 ")){
            if(line.contains("logical_address: 0x05 ") && line.contains("display_name: AV AMP power_status: 0 "))ampHere=true;
            if(line.contains("logical_address: 0x04 ") && line.contains("display_name: PlayStation 5 power_status: 0 "))consoleHere=true;
        }
        if(line.trim().equals("mSystemAudioMute: false"))soundOn=true;
        int at=line.indexOf(" message=<");
        if(at<0)return;
        String wire=line.substring(at+9).trim();
        if(line.contains("[R] time="))received(wire,line.trim());
        else if(line.contains("[S] time="))sentByTcl(wire,line.trim());
    }
    Action target(Status s){
        if(!s.enabled() || !s.ready() || !ampHere || !soundOn || s.muted())return Action.NONE;
        if(ps5 && consoleHere)return Action.ANNOUNCE_TV;
        if(tv)return Action.REQUEST_AUDIO;
        return Action.NONE;
    }
    private static boolean recent(String event,long wallTime,int life){
        long when=stamp(event);
        return when>=0 && wallTime-when>=1900 && wallTime-when<life;
    }
    String recent(long wallTime){
        if(recent(sat,wallTime,15000))return sat;
        if(!ps5 || !consoleHere || !ampHere || !recent(console,wallTime,30000))return null;
        // Do not fight a console reacting immediately to our own announcement.
        long previous=stamp(announcement);
        if(previous>=0 && stamp(console)-previous<6000)return null;
        return console;
    }
    boolean transmitted(Action action,SatRoute before){
        if(!tv)return false;
        if(action==Action.ANNOUNCE_TV)return announcement!=null&&!announcement.equals(before.announcement);
        return action==Action.REQUEST_AUDIO && request!=null&&!request.equals(before.request);
    }
    static final class Guard {
        private long next, lastAuto=-1, previousAuto=-1;
        private String usedSat, usedConsole;
        Action choose(Status state,boolean manual,long now,long wallTime){
            if(now<next)return Action.NONE;
            if(!manual){
                String current=state.route.recent(wallTime);
                if(current==null || current.equals(usedSat) || current.equals(usedConsole))return Action.NONE;
                if(previousAuto>=0 && now-previousAuto<30000)return Action.NONE;
            }
            return state.route.target(state);
        }
        void sent(Status state,long now,boolean manual){
            usedSat=state.route.sat;
            usedConsole=state.route.console;
            if(!manual){previousAuto=lastAuto;lastAuto=now;}
            next=now+5500;
        }
    }
}
