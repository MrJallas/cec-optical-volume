package tv.sony;

/** Decides when it is safe to request the live HDMI session. No Android dependencies. */
final class Recovery {
    enum Action { WAIT, READY, REQUEST, MUTED }
    private static final long[] BACKOFF={6500,15000,35000,90000};
    private boolean asleep, previouslyActive, nativePending;
    private static final long NATIVE_TIMEOUT=12000, UNKNOWN_TIMEOUT=3500;
    boolean checkingMedia(){return nativePending;}
    // Close once per wake. Never unmute, and never release control for a later user mute.
    boolean waitForMedia(long now,Boolean muted){
        if(!nativePending)return false;
        long limit=muted==null?UNKNOWN_TIMEOUT:NATIVE_TIMEOUT;
        if(!Boolean.FALSE.equals(muted) && now-wake<limit)return true;
        nativePending=false;
        return false;
    }
    private static final long RESUME_WINDOW=20000;
    void activated(){previouslyActive=true;}
    boolean asleep(){return asleep;}
    // Only a verified session can protect the optical buttons before CEC returns.
    boolean resuming(long now){
        return previouslyActive && !asleep && wake>=0 && now>=wake && now-wake<RESUME_WINDOW;
    }
    private long lastSuspend=-1, wake=-1, missing=-1, retryAt;
    private int attempts;
    private String triedMute,readingMute;
    private long readAgain;
    // elapsedRealtime is measured from boot, including time spent asleep.
    long sinceWake(long now){return wake<0?now:now-wake;}
    boolean eligible(long now,Status s){
        long age=sinceWake(now);
        return age>=0 && age<90000 && s.mutedByTcl() && s.muteKey!=null && !s.muteKey.equals(triedMute);
    }
    void consumed(Status s){triedMute=s.muteKey;}
    // TCL writes the diagnostic record asynchronously. Retry only the read.
    void unconfirmed(long now,Status s){
        if(s.muteKey.equals(readingMute))consumed(s);
        else {readingMute=s.muteKey;readAgain=now+1150;}
    }

    // Return true if an existing listener must be dropped, even if Android
    // suspended between two polls and re-used the same Bluetooth input number.
    boolean observe(boolean awake,long now,long suspended) {
        boolean gap=lastSuspend>=0 && suspended-lastSuspend>1000;
        lastSuspend=suspended;
        if(!awake){asleep=true;return true;}
        if(!asleep && !gap)return false;
        asleep=false;
        wake=now;
        nativePending=true;
        reset();
        return true;
    }
    void unavailable(){missing=-1;}
    private void reset(){unavailable();retryAt=0;attempts=0;}
    boolean settling(long now){return asleep || (wake>=0 && now-wake<2500);}
    Action decide(long now,Status s,boolean optical,boolean remote,boolean live) {
        if(settling(now)||!optical||!remote||!s.enabled()||!s.sony){
            missing=-1;
            return Action.WAIT;
        }
        if(live && s.ready())return Action.READY;
        if(live || !s.canRequest()){missing=-1;return Action.WAIT;}
        if(missing<0)missing=now;
        // Give the TV's own discovery + mute handshake time to finish.
        if(now-missing<4200 || now<retryAt || (wake>=0 && now-wake<8000))return Action.WAIT;
        if(s.value<0 || (s.value&127)>100)return Action.WAIT;
        if(s.muted() && !eligible(now,s))return Action.MUTED;
        if(s.muted() && s.muteKey.equals(readingMute) && now<readAgain)return Action.WAIT;
        return Action.REQUEST;
    }
    void requested(long now) {
        retryAt=now+BACKOFF[attempts];
        if(attempts<BACKOFF.length-1)attempts++;
    }
    void stable(long now,long since){if(now-since>=15000)reset();}
}
