package tv.sony;
final class Buttons {
    static final int UP=24, DOWN=25, MUTE=164;
    // Local action, never an Android or CEC key.
    static final int RETURN_TV=1001;
    // Only accept the three media keys from the TCL consumer control.
    static int volume(String line) {
        int start=line.indexOf("EV_KEY");
        if(start<0||(!line.contains("KEY_VOLUME")&&!line.contains("KEY_MUTE")))return 0;
        line=line.substring(start);
        String[] parts=line.trim().split("\\s+");
        if(parts.length!=3||!"EV_KEY".equals(parts[0]))return 0;
        int key=parts[1].equals("KEY_VOLUMEUP")?UP:parts[1].equals("KEY_VOLUMEDOWN")?DOWN:parts[1].equals("KEY_MUTE")?MUTE:0;
        if(parts[2].equals("DOWN"))return key;
        if(parts[2].equals("UP"))return -key;
        return 0;
    }
    static boolean moved(int initial,int after,int key){
        if(initial<0||after<0||(initial&127)>100||(after&127)>100)return false;
        int diff=(after&127)-(initial&127);
        return key==DOWN?diff<0:key==UP?diff>0:key==MUTE&&((initial^after)&128)!=0;
    }
    static boolean canRetry(int level,int key,boolean noResponse,boolean pending,long elapsed){
        return noResponse&&!pending&&elapsed<=1100&&retry(level,key);
    }
    static boolean retry(int initial,int key){
        if(initial<0||initial>100)return false;
        return (key==DOWN&&initial>0)||(key==UP&&initial<98);
    }
}
