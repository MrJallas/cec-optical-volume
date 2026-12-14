package io.github.mrjallas.cecvolume;

import android.content.Context;
import android.os.Build;
import com.tananaev.adblib.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.Timer;
import java.util.TimerTask;
import java.util.concurrent.TimeUnit;

final class LocalStart {
    private static final int PORT=5555;
    private enum Action { BOOT, ACTIVATE, RETURN_TV }
    static boolean compatible(){
        return Build.PRODUCT.equals("G15_4K_GB") && Build.DEVICE.equals("G15") && Build.VERSION.SDK_INT==34;
    }
    private static String operation(Context c,Action action)throws IOException{
        String asset=action==Action.RETURN_TV?"voltar.sh":"iniciar.sh";
        try(InputStream in=c.getAssets().open(asset)){
            byte[] script=in.readAllBytes();
            if(script.length>3500)throw new IOException();
            return "shell:"+new String(script,StandardCharsets.UTF_8);
        }
    }
    private static Result result(AdbStream stream,Action action)throws Exception{
        StringBuilder answer=new StringBuilder();
        while(answer.length()<512){
            answer.append(new String(stream.read(),StandardCharsets.UTF_8));
            for(String line:answer.toString().split("\n")){
                if(line.trim().startsWith("SONY3_") && answer.indexOf("\n",answer.indexOf("SONY3_"))>=0)
                    return action==Action.RETURN_TV ? Result.returnResponse(line) : Result.response(line);
            }
        }
        return Result.WAIT;
    }
    static Result run(Context ctx,boolean foreground){
        return execute(ctx,foreground?Action.ACTIVATE:Action.BOOT);
    }
    static Result returnToTv(Context ctx){
        return execute(ctx,Action.RETURN_TV);
    }
    // Only explicit activation may wait for authorization. The manual request
    // uses the existing local identity and never runs the startup script.
    private static synchronized Result execute(Context ctx,Action action){
        if(!compatible())return Result.BUILD;
        boolean foreground=action==Action.ACTIVATE;
        LocalIdentity id;
        try{id=LocalIdentity.load(false);}catch(Exception e){return Result.KEY;}
        if(id==null)return Result.AUTH;
        if(action==Action.BOOT && !Boot.enabled(ctx))return Result.OFF;
        Timer deadline=new Timer(true);
        Thread current=Thread.currentThread();
        try(Socket socket=new Socket()){
            deadline.schedule(new TimerTask(){
                @Override public void run(){
                    try{socket.close();}catch(IOException ignored){}
                    current.interrupt();
                }
            },foreground?65000:17000);
            InetAddress local=InetAddress.getByAddress(new byte[]{127,0,0,1});
            socket.connect(new InetSocketAddress(local,PORT),2200);
            socket.setSoTimeout(foreground?55000:12500);
            try(AdbConnection adb=AdbConnection.create(socket,id)){
                if(!adb.connect(foreground?50:5,TimeUnit.SECONDS,!foreground))return Result.AUTH;
                if(current.isInterrupted())return action==Action.RETURN_TV?Result.WAIT:Result.OFF;
                if(action==Action.BOOT && !Boot.enabled(ctx))return Result.OFF;
                try(AdbStream stream=adb.open(operation(ctx,action))){return result(stream,action);}
            }
        }catch(AdbAuthenticationFailedException e){return Result.AUTH;}
        catch(ConnectException|SocketTimeoutException e){return Result.PORT;}
        catch(InterruptedException e){return Result.WAIT;}
        catch(Exception e){return Result.WAIT;}
        finally{deadline.cancel();}
    }
}
