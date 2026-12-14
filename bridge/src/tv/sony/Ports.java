package tv.sony;
import java.util.Objects;

/** Exact TCL names only. Event numbers can change after sleep or reconnection. */
final class Ports {
    static final int IR=0, BT=1;
    private final String[] paths=new String[2];
    private String path;
    void parse(String raw) {
        String line=raw.trim();
        if(line.startsWith("add device ")){
            String candidate=line.substring(line.lastIndexOf(' ')+1);
            path=candidate.matches("/dev/input/event[0-9]+")?candidate:null;
        }else if(path!=null && line.startsWith("name:")){
            String name=line.substring(5).trim();
            if(name.equals("\"venus_IR_input\""))paths[IR]=path;
            if(name.equals("\"BT_RC813A_B4 Consumer Control\""))paths[BT]=path;
            path=null;
        }
    }
    String path(int i){return paths[i];}
    boolean any(){return paths[IR]!=null || paths[BT]!=null;}
    boolean same(Ports other){
        return other!=null && Objects.equals(paths[IR],other.paths[IR])
                           && Objects.equals(paths[BT],other.paths[BT]);
    }
    String label(){
        if(paths[IR]!=null)return paths[BT]==null?"IR":"IR+BT";
        return paths[BT]==null?"none":"BT";
    }
}
