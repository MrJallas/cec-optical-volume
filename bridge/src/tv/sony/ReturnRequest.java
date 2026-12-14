package tv.sony;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;

/** One fixed operation, no caller-provided parameters or commands. */
final class ReturnRequest {
    private static final File flag=new File(Bridge.BASE+".voltar");
    private static final int TTL=4000;
    static boolean send() throws Exception{
        if(!Bridge.running() || !Bridge.OWNER.exists() || Bridge.STOP.exists() ||
           !Bridge.tv.optical() || !Bridge.tv.cec() || !Bridge.tv.blocked())return false;
        Status live=Status.read();
        if(live.route.target(live)==SatRoute.Action.NONE)return false;
        return create();
    }
    static boolean create()throws IOException{
        if(flag.exists() && !fresh())discard();
        return flag.createNewFile();
    }
    private static boolean fresh(){
        long age=System.currentTimeMillis()-flag.lastModified();
        return age>=0 && age<=TTL && Files.isRegularFile(flag.toPath(), LinkOption.NOFOLLOW_LINKS);
    }
    static boolean take(){
        if(!flag.exists())return false;
        boolean valid=fresh();
        return flag.delete() && valid;
    }
    static void discard(){if(flag.exists())flag.delete();}
}
