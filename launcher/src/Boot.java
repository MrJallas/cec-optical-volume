package io.github.mrjallas.cecvolume;

import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.*;
import java.text.DateFormat;
import java.util.Date;

public final class Boot extends BroadcastReceiver {
    static final int JOB=7000;
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("boot",Context.MODE_PRIVATE);}
    static boolean enabled(Context c){return prefs(c).getBoolean("enabled",false);}
    static void save(Context c,Result r){
        prefs(c).edit().putString("last",r.name()).putLong("date",System.currentTimeMillis()).apply();
    }
    static String last(Context c) {
        SharedPreferences p=prefs(c);
        if(!p.contains("last"))return "Ative uma vez para iniciar o controle de volume quando a TV ligar.";
        Result result=Result.valueOf(p.getString("last","OFF"));
        DateFormat fmt=DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT);
        return fmt.format(new Date(p.getLong("date",0)))+"   ·   "+result.text;
    }
    static void enable(Context ctx,boolean on){
        prefs(ctx).edit().putBoolean("enabled",on).apply();
        if(!on){
            ctx.getSystemService(JobScheduler.class).cancel(JOB);
            save(ctx,Result.OFF);
        }
    }
    @Override public void onReceive(Context ctx,Intent event){
        if(!Intent.ACTION_BOOT_COMPLETED.equals(event.getAction()) || !enabled(ctx))return;
        prefs(ctx).edit().putInt("tries",0).apply();
        save(ctx,Result.PENDING);
        try{
            JobInfo job=new JobInfo.Builder(JOB,new ComponentName(ctx,StartJob.class))
                    .setMinimumLatency(12000).setOverrideDeadline(35000)
                    .setBackoffCriteria(15000,JobInfo.BACKOFF_POLICY_LINEAR).build();
            int result=ctx.getSystemService(JobScheduler.class).schedule(job);
            if(result!=JobScheduler.RESULT_SUCCESS)save(ctx,Result.SCHEDULE);
        }catch(RuntimeException e){save(ctx,Result.SCHEDULE);}
    }
}
