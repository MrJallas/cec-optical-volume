package tv.sony;
import java.nio.file.*;
public final class Check{
  static int count;
  static void check(boolean result){if(!result)throw new AssertionError("Caso "+(count+1));count++;}
  static final String AMP="CEC: logical_address: 0x05 device_type: 5 cec_version: 5 vendor_id: 524358 display_name: AV AMP power_status: 0 physical_address: 0x1000";
  static final String[] SETTINGS={"mPowerStatus: 0","hdmi_cec_enabled (int): 1 (default: 1)",
    "system_audio_control (int): 1 (default: 1)","volume_control_enabled (int): 1 (default: 1)",
    "mSystemAudioControlFeatureEnabled: true",AMP,"mSystemAudioActivated: false"};
  static final String REPORT="[R] time=2026-12-11 21:43:43 message=<Report Audio Status> 50:7A:";
  static Status disconnected(int skip) {
    Status s=new Status();
    for(int i=0;i<SETTINGS.length;i++)if(i!=skip)s.parse(SETTINGS[i]);
    s.parse("[S] time=2026-12-11 21:27:22 message=<Standby> 0F:36 (ACK)");
    s.parse("[R] time=2026-12-11 21:27:22 message=<Set System Audio Mode> 5F:72:00");
    s.parse(REPORT+"1C");
    return s;
  }
  static void recovery(){
    Recovery r=new Recovery();
    Status s=disconnected(-1);
    check(s.canRequest());
    for(int i=0;i<SETTINGS.length;i++)check(!disconnected(i).canRequest());
    Status other=disconnected(5);
    other.parse(AMP.replace("524358","524359"));
    other.parse(AMP.replace("power_status: 0","power_status: 1"));
    check(!other.canRequest());
    check(!r.observe(true,0,0));
    check(r.observe(false,500,0));
    check(r.decide(40000,s,true,true,false)==Recovery.Action.WAIT);
    check(r.observe(true,50000,30000));
    check(!r.observe(true,50010,30000));
    check(r.decide(51000,s,true,true,false)==Recovery.Action.WAIT);
    check(r.decide(53000,s,true,true,false)==Recovery.Action.WAIT);
    check(r.decide(57500,s,true,true,false)==Recovery.Action.WAIT);
    check(r.decide(58000,s,true,true,false)==Recovery.Action.REQUEST);
    r.requested(58000);
    check(r.decide(64499,s,true,true,false)==Recovery.Action.WAIT);
    check(r.decide(64500,s,true,true,false)==Recovery.Action.REQUEST);
    r.requested(64500);
    check(r.decide(79000,s,true,true,false)==Recovery.Action.WAIT);
    check(r.decide(80000,s,true,true,false)==Recovery.Action.REQUEST);
    check(r.decide(81000,s,false,true,false)==Recovery.Action.WAIT);
    check(r.decide(91000,s,true,false,false)==Recovery.Action.WAIT);
    check(r.decide(95000,s,true,true,true)==Recovery.Action.WAIT);
    check(r.decide(96000,s,true,true,false)==Recovery.Action.WAIT);
    s.parse("[S] time=2026-12-11 21:43:46 message=<User Control Pressed> 05:44 <Keycode type = Volume mute> (ACK)");
    s.parse(REPORT+"9C");s.parse(REPORT+"9C");
    check(s.mutedByTcl());
    check(r.decide(101000,s,true,true,false)==Recovery.Action.REQUEST);
    Status muted=disconnected(-1);
    muted.parse(REPORT+"9C");
    check(!muted.mutedByTcl());
    check(r.decide(101100,muted,true,true,false)==Recovery.Action.MUTED);
    check(r.decide(141000,s,true,true,false)==Recovery.Action.MUTED);
    check(r.observe(true,153000,37000));
    check(r.decide(153500,s,true,true,false)==Recovery.Action.WAIT);
    s.parse(REPORT+"1C");s.parse(REPORT+"9C");
    check(!s.mutedByTcl());
    s.parse("mSystemAudioActivated: true");
    check(!s.canRequest());
    check(r.decide(163000,s,true,true,true)==Recovery.Action.READY);
    check(r.decide(363000,s,true,true,true)==Recovery.Action.READY);
    r.stable(363000,163000);
    Taps taps=new Taps();
    taps.accept(25,100);taps.clear();
    check(taps.take(101)==0);taps.accept(25,102);check(taps.take(103)==0);taps.accept(-25,170);check(taps.take(171)==25);
  }
  static Ports ports(String... lines){
    Ports p=new Ports();
    for(String line:lines)p.parse(line);
    return p;
  }
  static void physicalRemote(){
    String a="add device 4: /dev/input/event0";
    String b="add device 5: /dev/input/event4";
    String ir="  name:     \"venus_IR_input\"";
    String bt="  name:     \"BT_RC813A_B4 Consumer Control\"";
    Ports one=ports(a,ir);
    check(one.any()&&one.label().equals("IR"));
    check(one.path(Ports.IR).equals("/dev/input/event0")&&one.path(Ports.BT)==null);
    check(ports(b,bt).label().equals("BT"));
    check(ports(a,ir,b,bt).label().equals("IR+BT"));
    check(ports(a,ir,b,bt).same(ports(b,bt,a,ir)));
    check(!one.same(ports(a,ir,b,bt)));
    check(!one.same(ports(b,ir)));
    check(!one.same(null));
    check(!ports(a,"name: \"virtual-remote\"",b,"name: \"virtual-search\"").any());
    check(!ports(a,"name: \"BT_RC813A_B4\"",b,"name: \"venus_IR_input other\"").any());
    check(!ports("add device 0: /dev/input/event1/other",bt).any());
    int down=Buttons.volume("[ 120869.694581] EV_KEY       KEY_VOLUMEDOWN       DOWN");
    int up=Buttons.volume("[ 120869.784677] EV_KEY       KEY_VOLUMEDOWN       UP");
    check(down==25&&up==-25);
    Taps t=new Taps();
    t.accept(Ports.IR,down,0);t.accept(Ports.IR,up,90);
    check(t.take(100)==25&&t.take(101)==0);
    t.accept(Ports.BT,down,165);t.accept(Ports.BT,up,220);
    check(t.take(230)==0);
    t.accept(Ports.BT,down,530);t.accept(Ports.BT,up,590);
    check(t.take(600)==25);
    t.accept(Ports.IR,24,710);t.accept(Ports.BT,24,720);
    check(t.take(750)==24&&t.take(751)==0);
    t.accept(Ports.IR,-24,780);t.accept(Ports.BT,24,1100);check(t.take(1110)==0);
    t.clear();t.accept(Ports.IR,164,1200);t.accept(Ports.BT,164,1230);t.accept(Ports.IR,-164,1234);t.accept(Ports.BT,-164,1237);
    check(t.take(1240)==164&&t.take(1250)==0);
    t.clear();t.accept(Ports.IR,25,1350);t.clear();check(t.take(1370)==0);
  }
  static void nativeMedia(){
    Recovery r=new Recovery();
    check(!r.checkingMedia());
    r.activated();
    r.observe(false,100,0);
    check(r.observe(true,1000,0) && r.checkingMedia());
    check(r.waitForMedia(1000,true));
    check(r.waitForMedia(1829,true));
    check(!r.waitForMedia(1830,false));
    check(!r.checkingMedia() && !r.waitForMedia(2000,true));
    check(r.observe(true,30000,15000));
    check(r.waitForMedia(39200,true));
    check(!r.waitForMedia(39300,false));
    check(!r.waitForMedia(39400,null));
    r.observe(false,40000,15000);
    r.observe(true,50000,15000);
    check(r.waitForMedia(53499,null));
    check(!r.waitForMedia(53500,null));
    r.observe(false,60000,15000);
    r.observe(true,70000,15000);
    check(r.waitForMedia(81999,true));
    check(!r.waitForMedia(82000,true));
    check(!r.checkingMedia());
    r.observe(false,83000,15000);
    r.observe(true,85000,15000);
    check(!r.waitForMedia(85000,false));
  }
  static void wakeWindow(){
    Recovery r=new Recovery();
    check(!r.resuming(0));
    check(r.observe(false,10,0)&&r.asleep());
    check(r.observe(true,20000,0)&&!r.asleep());
    check(!r.resuming(20600)); // No verified session to protect yet.
    r.activated();
    r.observe(false,80000,0);
    check(!r.resuming(80001));
    long wake=3600000;
    check(r.observe(true,wake,2800000));
    check(r.resuming(wake)&&r.settling(wake));
    check(r.resuming(wake+8490)&&!r.settling(wake+8490));
    check(r.resuming(wake+14492));
    check(r.resuming(wake+19999));
    check(!r.resuming(wake+20000));
    check(!r.observe(true,wake+20001,2800000));
    check(!r.resuming(wake+20001));
    check(r.observe(true,wake+60000,2837000)&&r.resuming(wake+60001));
    Taps t=new Taps();
    t.accept(Ports.IR,25,0);t.detach(Ports.BT);
    check(t.take(12)==0);
    t.accept(Ports.IR,-25,20);check(t.take(21)==25);
    t.accept(Ports.BT,24,450);t.detach(Ports.BT);
    check(t.take(465)==0);
    t.accept(Ports.BT,24,750);
    check(t.take(780)==24);
    t.detach(Ports.BT);
    t.accept(Ports.IR,24,830);check(t.take(890)==0);
  }
  static final String RECEIVER="[R] time=2026-12-12 19:45:23 message=";
  static final String SAT=RECEIVER+"<Routing Change> 5F:80:10:00:11:00";
  static final String INFO=RECEIVER+"<Routing Information> 5F:81:11:00";
  static final String GAME=RECEIVER+"<Active Source> 4F:82:10:00";
  static final String SENT="[S] time=2026-12-12 19:45:27 message=";
  static final String DECLARE=SENT+"<Active Source> 0F:82:00:00 (ACK)";
  static final String SOUND=SENT+"<System Audio Mode Request> 05:70:00:00 (ACK)";
  static final long WHEN=java.time.LocalDateTime.of(2026,12,12,19,45,23).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
  static Status route(boolean console,String...lines){
      Status s=disconnected(5);
      s.parse(AMP+" port_id: 1");
      s.parse("mSystemAudioActivated: true");
      s.parse("mSystemAudioMute: false");
      s.parse(console?"mActiveSource: (0x04, 0x1000)":"mActiveSource: (0x00, 0x0000)");
      s.parse("CEC: logical_address: 0x04 device_type: 4 cec_version: 5 vendor_id: 524358 display_name: PlayStation 5 power_status: 0 physical_address: 0x1000 port_id: 1");
      for(String line:lines)s.parse(line);
      return s;
  }
  static void inputReturn(){
      SatRoute.Action no=SatRoute.Action.NONE, announce=SatRoute.Action.ANNOUNCE_TV, audio=SatRoute.Action.REQUEST_AUDIO;
      SatRoute.Guard g=new SatRoute.Guard();
      Status p=route(true,INFO,SENT+"<Set Stream Path> 0F:86:10:00 (ACK)",GAME);
      check(g.choose(p,false,0,WHEN+500)==no);
      check(g.choose(p,false,0,WHEN+1900)==announce);
      check(g.choose(p,false,0,WHEN+15000)==no);
      check(g.choose(p,false,0,WHEN-1)==no);
      Status t=route(false,SAT);
      check(g.choose(t,false,500,WHEN+3000)==audio);
      check(g.choose(route(false),false,0,WHEN+3000)==no);
      check(g.choose(route(false),true,0,WHEN+3000)==audio);
      check(g.choose(route(true),true,0,WHEN+3000)==announce);
      for(String msg:new String[]{DECLARE,SOUND,SENT+"<Standby> 0F:36 (ACK)",SAT.replace("11:00","12:00"),
          INFO.replace("11:00","13:00"),GAME.replace("10:00","30:00"),SENT+"<Routing Change> 0F:80:10:00:20:00 (ACK)"}){
          check(g.choose(route(true,SAT,msg),false,0,WHEN+3000)==no);
      }
      check(g.choose(route(true,SAT.replace("5F:80","4F:80")),false,0,WHEN+3000)==no);
      check(g.choose(route(true,INFO.replace("12-12","13-13")),false,0,WHEN+3000)==no);
      check(g.choose(route(true,SAT,REPORT+"9C"),true,0,WHEN+3000)==no);
      check(g.choose(route(true,SAT,"mActiveSource: (0x08, 0x2000)"),true,0,WHEN+3000)==no);
      check(route(false,SAT,SOUND).route.transmitted(audio,t.route));
      check(!route(false,SAT).route.transmitted(audio,t.route));
      check(route(false,INFO,DECLARE).route.transmitted(announce,p.route));
      check(!route(false,INFO,DECLARE).route.transmitted(announce,route(false,DECLARE).route));
      g.sent(p,500,false);
      check(g.choose(t,false,5900,WHEN+7000)==no);
      check(g.choose(p,false,7000,WHEN+8000)==no);
      check(g.choose(t,false,7000,WHEN+8000)==audio);
      check(g.choose(p,true,7000,WHEN+8000)==announce);
      for(int i:new int[]{Ports.BT,Ports.IR}){
          Taps a=new Taps();
          a.accept(i,164,100);check(a.pending() && a.take(120)==0);
          a.accept(i,-164,200);check(a.take(202)==164);
          a.accept(i,164,500);a.accept(i,164,1050);check(a.take(1510)==0);
          a.accept(i,-164,2500);check(a.take(2501)==0);
          a.accept(i,-164,2550);check(a.take(2551)==0);
          a.accept(i,164,3100);a.detach(i);a.accept(i,-164,5500);check(a.take(5502)==0);
          a.accept(i,164,6100);a.accept(i,25,6400);check(a.take(6410)==0);
          a.accept(i,-25,6450);check(a.take(6451)==25);a.accept(i,-164,8100);check(a.take(8101)==0);
          a.accept(i,164,8200);a.accept(1-i,164,8250);a.accept(1-i,-164,10100);
          check(a.take(10105)==0);a.accept(i,-164,10200);check(a.take(10201)==0);
          a.accept(i,164,10500);a.clear();a.accept(i,-164,12600);check(a.take(12601)==0);
      }
  }
  static void sonyWake(){
      String select=RECEIVER.replace("[R]","[S]")+"<Set Stream Path> 0F:86:10:00 (ACK)";
      String request=RECEIVER.replace("[R]","[S]")+"<System Audio Mode Request> 05:70:10:00 (ACK)";
      String view=RECEIVER+"<Text View On> 40:0D";
      String abort=SENT+"<Feature Abort> 04:00:0D:04 (ACK)";
      String off=SENT+"<Report Power Status> 04:90:01 (ACK)";
      SatRoute.Action no=SatRoute.Action.NONE, announce=SatRoute.Action.ANNOUNCE_TV;
      SatRoute.Guard g=new SatRoute.Guard();
      Status waking=route(true,select,GAME,request,RECEIVER+"<Set System Audio Mode> 5F:72:01",REPORT+"AF");
      check(g.choose(waking,false,1500,WHEN+2000)==no);
      check(g.choose(waking,false,3500,WHEN+4000)==no);
      waking.parse(REPORT+"2F");
      check(g.choose(waking,false,6000,WHEN+6000)==announce);
      check(g.choose(waking,false,21500,WHEN+22000)==announce);
      check(g.choose(waking,false,31500,WHEN+30000)==no);
      check(g.choose(route(true,view,GAME),false,6000,WHEN+6100)==announce);
      check(g.choose(route(true,select,GAME),false,6000,WHEN+6100)==announce);
      check(g.choose(route(true,request),false,6000,WHEN+6100)==announce);
      check(g.choose(route(true,request.replace("ACK","NACK")),false,6000,WHEN+6100)==no);
      check(g.choose(route(true,request.replace("10:00","20:00")),false,6000,WHEN+6100)==no);
      check(g.choose(route(true,view,GAME.replace("19:45:23","19:45:31")),false,6000,WHEN+11000)==no);
      for(Status s:new Status[]{route(true,view,abort,GAME), route(true,view,GAME,off),
          route(true,request,SOUND),route(true,request,DECLARE),route(true,GAME),route(true,view),
          route(false,view,GAME),route(false,request),route(true,request,SENT+"<Standby> 0F:36 (ACK)"),
          route(true,request,RECEIVER+"<Set System Audio Mode> 5F:72:00"),
          route(true,request,RECEIVER+"<Active Source> 8F:82:20:00")}){
          check(g.choose(s,false,6000,WHEN+6000)==no);
      }
      g.sent(waking,6000,false);
      check(g.choose(waking,false,13000,WHEN+14000)==no);
      Status next=route(true,view.replace("19:45:23","19:45:35"),GAME.replace("19:45:23","19:45:35"));
      check(g.choose(next,false,15000,WHEN+15000)==announce);
      g.sent(next,15000,false);
      check(g.choose(route(true,SAT.replace("19:45:23","19:45:43")),false,23000,WHEN+23000)==no);
      check(g.choose(route(true),true,23000,WHEN+23000)==announce);
      check(g.choose(route(true,DECLARE,view.replace("19:45:23","19:45:28"),GAME.replace("19:45:23","19:45:28")),false,40000,WHEN+10000)==no);
      for(int i=0;i<2;i++){
          Taps mute=new Taps();
          mute.accept(i,164,5);mute.accept(i,-164,805);check(mute.take(810)==0);
          mute.accept(i,164,1000);mute.accept(i,-164,5000);check(mute.take(5005)==0);
          mute.accept(i,164,6000);mute.accept(i,-164,6090);check(mute.take(6092)==164);
          check(mute.take(6100)==0);
      }
  }
  public static void main(String[] args)throws Exception{
    check(Buttons.volume("EV_KEY       KEY_VOLUMEUP        DOWN")==24);
    check(Buttons.volume("EV_KEY KEY_VOLUMEDOWN UP")==-25);
    check(Buttons.volume("EV_KEY KEY_MUTE DOWN")==164);
    check(Buttons.volume("EV_KEY KEY_VOLUMEUP REPEAT")==0);
    check(Buttons.volume("EV_KEY KEY_SEARCH DOWN")==0);
    check(Buttons.volume("EV_SYN SYN_REPORT 0")==0);
    check(Buttons.moved(31,32,24));
    check(!Buttons.moved(33,32,24));
    check(Buttons.moved(33,32,25));
    check(Buttons.moved(32,160,164));
    check(!Buttons.moved(32,32,25));
    check(!Buttons.retry(30,164));
    check(!Buttons.retry(98,24));
    check(!Buttons.retry(0,25));
    check(!Buttons.retry(129,25));
    check(Buttons.retry(32,25));
    Status s=new Status();
    s.parse("  mSystemAudioActivated: true");
    s.parse("    CEC: logical_address: 0x05 device_type: 5 cec_version: 5 vendor_id: 524358 display_name: AV AMP power_status: 0 physical_address: 0x1000 port_id: 1");
    check(s.ready());
    s.parse("    [S] time=2026-12-11 20:37:58 message=<User Control Pressed> 05:44 <Keycode type = Volume down> (ACK)");
    check(s.value==-1);
    s.parse("    [R] time=2026-12-11 20:37:58 message=<Report Audio Status> 50:7A:20");
    check(s.value==32);
    s.parse("    [R] time=2026-12-11 20:37:59 message=<Report Audio Status> 50:7A:A0");
    check(s.value==160);
    int[] panel={14,15,16,17,18,19,20,21,22};
    int[] wire ={18,20,21,22,24,25,27,28,29};
    for(int i=0;i<wire.length;i++)check(SonyScale.panel(wire[i])==panel[i]);
    for(int i=0;i<=74;i++)check(SonyScale.panel(i*100/74)==i);
    check(SonyScale.panel(127)==-1);
    check(SonyScale.panel(-1)==-1);
    check(SonyScale.panel(128+22)==17);
    Taps t=new Taps();t.accept(25,0);check(t.take(1)==0);
    t.accept(25,850);check(t.take(851)==0);
    t.accept(-25,900);check(t.take(901)==25);
    t.accept(25,1000);t.accept(-25,1030);t.accept(25,1050);t.accept(-25,1055);
    check(t.take(1060)==25);check(t.take(1100)==0);
    t.accept(25,1250);t.accept(-25,1280);check(t.take(1601)==0);
    t.accept(25,1800);t.accept(-25,1810);t.accept(24,1830);check(t.take(1870)==24);
    check(!Buttons.canRetry(21,25,false,false,440));
    check(!Buttons.canRetry(21,25,true,true,500));
    check(!Buttons.canRetry(21,25,true,false,1200));
    check(Buttons.canRetry(21,25,true,false,530));
    for(int source:new int[]{Ports.IR,Ports.BT}){
        Taps held=new Taps();
        held.accept(source,25,10);check(held.pending() && held.take(20)==0);
        held.accept(source,25,950);check(!held.releaseCue(1509));
        check(held.releaseCue(1510));check(!held.releaseCue(1630));check(held.take(1800)==0);
        held.accept(source,-25,2010);check(held.take(2011)==Buttons.RETURN_TV);
        check(held.take(2050)==0 && !held.pending());
        held.accept(source,25,3000);held.accept(source,-25,3150);check(held.take(3152)==25);
        check(!held.releaseCue(5000));
        held.accept(source,25,6000);held.detach(source);held.accept(source,-25,8000);
        check(held.take(8001)==0 && !held.pending());
        held.accept(source,25,9000);held.clear();held.accept(source,-25,11000);
        check(held.take(11001)==0);
        held.accept(source,25,11200);held.accept(1-source,25,11250);held.accept(1-source,-25,11300);
        check(held.take(11301)==0);held.accept(source,-25,13200);check(held.take(13201)==Buttons.RETURN_TV);
        held.accept(source,25,15000);check(held.take(25001)==0 && !held.pending());
        held.accept(source,-25,25050);check(held.take(25051)==0);
        held.accept(source,25,26000);held.accept(source,-25,28000);check(held.take(28321)==0);
    }
    recovery();physicalRemote();nativeMedia();wakeWindow();inputReturn();sonyWake();
    System.out.println(count+" verificações locais passaram");
  }
}
