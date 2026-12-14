package tv.sony;
import java.io.*;
import java.util.Arrays;
import android.os.SystemClock;
import android.system.Os;
import android.system.ErrnoException;

/** Share one tap filter between the two possible physical transports. */
final class Remote implements AutoCloseable {
    final Taps taps=new Taps();
    private final Reader[] readers=new Reader[2];
    private String[] nodes;
    private long checkAt;

    static Ports find() throws Exception {
        Process scan=new ProcessBuilder("/system/bin/getevent","-lp").start();
        Ports result=new Ports();
        try(BufferedReader r=new BufferedReader(new InputStreamReader(scan.getInputStream()))){
            for(String line;(line=r.readLine())!=null;)result.parse(line);
        }finally{scan.destroy();}
        return result.any()?result:null;
    }
    private static String[] inventory(){
        String[] list=new File("/dev/input").list();
        if(list!=null)Arrays.sort(list);
        return list;
    }
    Remote(Ports selected)throws Exception {
        nodes=inventory();
        Ports latest=find();
        if(latest==null)throw new IOException("Controle desconectado");
        if(!selected.same(latest))selected=latest;
        try{
            for(int i=0;i<readers.length;i++){
                String path=selected.path(i);
                if(path!=null)attach(i,path);
            }
            Thread.sleep(130);
            if(!connected())throw new IOException("Sem acesso ao volume");
        }catch(Exception failure){close();throw failure;}
    }
    private final class Reader implements AutoCloseable {
        final int kind;
        final String path;
        final Process source;
        final long inode;
        volatile boolean ended;
        Reader(int kind,String path)throws Exception{
            this.kind=kind;this.path=path;
            inode=Os.stat(path).st_ino;
            source=new ProcessBuilder("/system/bin/getevent","-ql",path).start();
            Thread t=new Thread(this::read,"sony-vol-"+kind);
            t.setDaemon(true);t.start();
        }
        private void read(){
            try(BufferedReader r=new BufferedReader(new InputStreamReader(source.getInputStream()))){
                for(String line;!ended && (line=r.readLine())!=null;){
                    int k=Buttons.volume(line);
                    if(k!=0)synchronized(taps){
                        if(!ended)taps.accept(kind,k,SystemClock.elapsedRealtime());
                    }
                }
            }catch(IOException ignored){}finally{ended=true;}
        }
        boolean alive(){
            try{return !ended && source.isAlive() && Os.stat(path).st_ino==inode;}
            catch(ErrnoException e){return false;}
        }
        public void close(){
            synchronized(taps){ended=true;taps.detach(kind);}
            source.destroy();
        }
    }
    private void attach(int kind,String path)throws Exception{
        try{readers[kind]=new Reader(kind,path);}
        catch(ErrnoException | IOException e){
            // Bluetooth may disappear between enumeration and open.
            // A working IR path must keep its ownership during the handover.
            if(kind!=Ports.BT || readers[Ports.IR]==null || !readers[Ports.IR].alive())throw e;
            nodes=null;
        }
    }
    // Do not end the volume session when just one of the two paths changes.
    private boolean refresh()throws Exception{
        Ports fresh=find();
        if(fresh==null)return false;
        for(int i=0;i<readers.length;i++){
            Reader old=readers[i];
            String next=fresh.path(i);
            if(old!=null && old.path.equals(next) && old.alive())continue;
            if(old!=null){old.close();readers[i]=null;}
            if(next!=null)attach(i,next);
        }
        return true;
    }
    boolean connected()throws Exception{
        long now=SystemClock.elapsedRealtime();
        boolean lost=false;
        for(Reader reader:readers)if(reader!=null && !reader.alive())lost=true;
        if(lost||now>=checkAt){
            String[] current=inventory();
            if(lost || current==null || !Arrays.equals(nodes,current)){
                nodes=current;
                if(!refresh())return false;
            }
            checkAt=now+(nodes==null?2500:400);
        }
        for(Reader reader:readers)if(reader!=null && reader.alive())return true;
        return false;
    }
    void clear(){taps.clear();}
    int next(long wait)throws InterruptedException{return taps.poll(wait);}
    public void close(){for(Reader r:readers)if(r!=null)r.close();clear();}
}
