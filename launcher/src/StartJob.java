package io.github.mrjallas.cecvolume;
import android.app.job.*;
import android.os.*;

public final class StartJob extends JobService {
    private Thread worker;
    private int attempt;
    @Override public boolean onStartJob(JobParameters p) {
        if(!Boot.enabled(this))return false;
        attempt=Boot.prefs(this).getInt("tries",0)+1;
        if(attempt>5)return false;
        Boot.prefs(this).edit().putInt("tries",attempt).apply();
        final int n=attempt;
        worker=new Thread(()->{
            Thread mine=Thread.currentThread();
            Result r=LocalStart.run(getApplicationContext(),false);
            new Handler(Looper.getMainLooper()).post(()->{
                if(worker!=mine)return;
                worker=null;
                boolean on=Boot.enabled(this);
                if(on)Boot.save(this,r);
                jobFinished(p,on && r.retry(n));
            });
        },"VolumeBoot");
        worker.start();
        return true;
    }
    @Override public boolean onStopJob(JobParameters p){
        if(worker!=null)worker.interrupt();
        worker=null;
        return Boot.enabled(this)&&attempt<5;
    }
}
