package tv.sony;
import java.time.LocalDateTime;
import java.time.ZoneId;

/** Synthetic HDMI and firmware messages. Does not read device logs. */
public final class WakeMuteTest {
    static int checks;
    static void test(boolean value){ if(!value)throw new AssertionError("WakeMuteTest "+(checks+1));checks++; }
    static String event(boolean sent,int sec,String text){
        return (sent?"[S]":"[R]")+" time=2024-01-10 12:30:"+sec+" message=<"+text;
    }
    static String report(int sec,String value){ return event(false,sec,"Report Audio Status> 50:7A:"+value); }
    static String off=event(false,55,"Set System Audio Mode> 5F:72:00");
    static String on=event(false,54,"Set System Audio Mode> 5F:72:01");
    static String key=event(true,55,"User Control Pressed> 05:44 <Keycode type = Volume mute> (ACK)");
    static String ack=event(true,55,"User Control Release> 05:45 (ACK)");
    static String give=event(true,55,"Give Audio Status> 05:71 (ACK)");
    static Status parse(String... lines){
        Status s=new Status();
        for(String l:Check.SETTINGS)s.parse(l);
        for(String l:lines)s.parse(l);
        return s;
    }
    static Status twice(){
        return parse(event(true,40,"Standby> 0F:36 (ACK)"),off.replace(":55 ",":45 "),
          give.replace(":55 ",":47 "),report(48,"21"),key.replace(":55 ",":48 "),ack.replace(":55 ",":48 "),report(49,"A1"),
          event(false,52,"Set System Audio Mode> 50:72:01"),on,report(54,"21"),
          off,give,report(55,"21"),key,report(55,"A1"),ack,report(56,"A1"));
    }
    public static void main(String[] args)throws Exception{
        long time=LocalDateTime.of(2024,1,10,12,30,55).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        long wall=time+5100;
        String dfx="send:{\"className\":\"TclMuteControlAction\",\"pid\":123,\"uid\":1000,\"timeStamp\":"+
            (time+500)+",\"interfaceName\":\"start\",\"packageName\":\"com.android.server.hdmi\"}";
        test(WakeMute.matches(dfx,time,wall,18000));
        for(String bad:new String[]{"",dfx.replace("start","finish"),dfx.replace("1000","1050"),
                dfx.replace("Control","Filter"),dfx.replace("server.hdmi","elsewhere"),dfx.replace(Long.toString(time+500),Long.toString(time-5000))})
            test(!WakeMute.matches(bad,time,wall,18000));
        test(!WakeMute.matches(dfx,time,wall,1000));
        test(!WakeMute.matches(dfx,time,wall,90000));
        test(!WakeMute.matches(dfx,time,time+47000,51000));
        test(WakeMute.matches(dfx,time,time+35000,41000));
        test(!WakeMute.matches(dfx,time,time+3000,80000));
        test(!WakeMute.matches(dfx,time,time,18000));
        test(!WakeMute.matches(dfx,time-1000,wall,18000));
        Status s=twice();
        test(s.mutedByTcl() && s.value==0xA1);
        test(WakeMute.unchanged(s,twice(),false));
        test(!parse(off,report(55,"21"),key,report(55,"A1")).handshake());
        test(!parse(off.replace(":55 ",":45 "),give,report(55,"21"),key,report(55,"A1")).handshake());
        test(!parse(off,give,report(55,"21"),key,report(59,"A1")).handshake());
        test(!parse(off,give,report(55,"21"),key.replace(":55 ",":58 "),report(59,"A1")).handshake());
        test(parse(off,give,report(55,"21"),key,ack,give,report(56,"A1")).handshake());
        test(!WakeMute.unchanged(s,twice(),true));
        test(!WakeMute.unchanged(s,twice(),null));
        test(!WakeMute.unchanged(s,parse(off,give,report(55,"22"),key,report(55,"A2")),false));
        test(!WakeMute.unchanged(s,parse(off,give,report(55,"21"),key.replace(":55 ",":56 "),report(56,"A1")),false));
        test(!parse(on,report(55,"21"),key,report(55,"A1")).mutedByTcl());
        test(!parse(off,report(55,"A1")).mutedByTcl());
        test(!parse(off,report(55,"21"),key.replace("(ACK)","(NACK)"),report(55,"A1")).mutedByTcl());
        test(!parse(report(55,"21"),off,key,report(55,"A1")).mutedByTcl());
        test(!parse(off,report(55,"21"),key,report(55,"A1"),key).mutedByTcl());
        test(!parse(off,report(55,"21"),key,report(55,"A1"),report(56,"21"),report(57,"A1")).mutedByTcl());
        test(!parse(off,report(55,"21"),key,report(55,"A1"),on).mutedByTcl());
        test(!parse(off,report(55,"21"),key,report(55,"A1"),off).mutedByTcl());
        test(parse(off,report(55,"21"),key,ack,report(56,"A1")).mutedByTcl());
        Recovery r=new Recovery();
        test(!r.eligible(90000,s));
        r.observe(false,500000,0); r.observe(true,600000,40000);
        test(r.eligible(618000,s));
        r.decide(613000,s,true,true,false);
        r.unconfirmed(618000,s);
        test(r.decide(619000,s,true,true,false)==Recovery.Action.WAIT);
        test(r.decide(619200,s,true,true,false)==Recovery.Action.REQUEST);
        r.unconfirmed(619200,s);
        test(r.decide(620000,s,true,true,false)==Recovery.Action.MUTED);
        r.consumed(s);test(!r.eligible(619000,s));
        test(!r.eligible(700000,twice()));
        test(!parse(off,give,report(55,"21"),key,report(56,"A2")).handshake());
        test(!new Recovery().eligible(18000,parse(off,report(55,"A1"))));
        test(new Recovery().eligible(18000,s));
        test(SatRoute.stamp(s.muteKey)==time);
        test(WakeMute.matches(dfx,SatRoute.stamp(s.muteKey),wall,18000));
        Recovery replay=new Recovery();
        replay.activated();
        replay.observe(false,590000,0);
        replay.observe(true,600000,9500);
        test(replay.decide(613000,s,true,true,false)==Recovery.Action.WAIT);
        test(replay.decide(618000,s,true,true,false)==Recovery.Action.REQUEST);
        replay.consumed(s);
        test(replay.decide(618500,s,true,true,false)==Recovery.Action.MUTED);
        System.out.println("Wake mute checks passed: "+checks);
    }
}
