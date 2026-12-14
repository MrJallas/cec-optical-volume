package tv.sony;

/** VOL- and mute are classified on release. A timer never sends a key. */
final class Taps {
    private static final long HOLD=1500, MAX_HOLD=10000;
    private final int[] held=new int[2];
    private int last,lastSource;
    private int deferred=-1;
    private boolean cueShown;
    private long pressed;
    private int pending;
    private long at;
    synchronized void clear(){held[0]=held[1]=last=pending=0;deferred=-1;cueShown=false;}
    synchronized void detach(int source){
        held[source]=0;
        if(deferred==source)deferred=-1;
        if(lastSource==source)pending=0;
    }
    private void queue(int action,long now){
        pending=action;
        at=now;
        notifyAll();
    }
    private void release(int source,int key,long now){
        if(held[source]!=key)return;
        held[source]=0;
        if(deferred!=source || last!=key)return;
        deferred=-1;
        long elapsed=now-pressed;
        if(elapsed<0 || elapsed>MAX_HOLD)return;
        if(key==Buttons.DOWN)queue(elapsed>=HOLD?Buttons.RETURN_TV:Buttons.DOWN,now);
        // Long MUTE belongs to the TCL accessibility shortcut.
        else if(key==Buttons.MUTE && elapsed<800)queue(Buttons.MUTE,now);
    }
    void accept(int k,long now){accept(Ports.BT,k,now);}
    synchronized void accept(int source,int k,long now){
        if(k==0)return;
        if(k<0){release(source,-k,now);return;}
        if(k==held[source])return;
        held[source]=k;
        // Only the originating reader may complete this hold.
        if(k==last && (deferred!=-1 || now-pressed<(source==lastSource?100:250)))return;
        lastSource=source;
        last=k;
        pressed=now;
        cueShown=false;
        if(k==Buttons.MUTE || k==Buttons.DOWN){
            deferred=source;
            return;
        }
        deferred=-1;
        queue(k,now);
    }
    synchronized boolean releaseCue(long now){
        if(deferred==-1 || last!=Buttons.DOWN || cueShown || now-pressed<HOLD || now-pressed>MAX_HOLD)return false;
        cueShown=true;
        return true;
    }
    synchronized int poll(long waitMillis) throws InterruptedException{
        if(pending==0&&waitMillis>0)wait(waitMillis);
        return take(android.os.SystemClock.elapsedRealtime());
    }
    synchronized int take(long now){
        if(deferred!=-1 && now-pressed>MAX_HOLD)deferred=-1;
        int result=pending;pending=0;
        return now-at>320?0:result;
    }
    synchronized boolean pending(){return pending!=0 || deferred!=-1;}
}
