package io.github.mrjallas.cecvolume;

import java.security.*;
import java.util.Arrays;
import java.util.Base64;
import com.tananaev.adblib.AdbCrypto;

public final class Checks {
    private static int count;
    static void check(boolean ok){
        if(!ok)throw new AssertionError("Caso "+(count+1));
        count++;
    }
    public static void main(String[] args)throws Exception{
        check(Result.response("SONY3_ALREADY\r\n")==Result.ALREADY);
        check(Result.response("SONY3_STARTED")==Result.STARTED);
        check(Result.response("SONY3_REQUESTED")==Result.WAIT);
        check(Result.returnResponse("SONY3_REQUESTED\r\n")==Result.REQUESTED);
        for(Result r:new Result[]{Result.BUILD,Result.FILE,Result.STOP,Result.WAIT})
            check(Result.returnResponse("SONY3_"+r.name())==r);
        for(String invalid:new String[]{"SONY3_REQUESTEDx","SONY3_STARTED","SONY3_ALREADY","SONY3_SETTING",""})
            check(Result.returnResponse(invalid)==Result.WAIT);
        for(Result r:Result.values()){
            check(r.ok()==(r==Result.ALREADY || r==Result.STARTED));
            check(!r.retry(5));
            check(r.retry(1)==(r==Result.WAIT || r==Result.PORT));
        }
        for(String invalid:new String[]{"","OK","SONY3_","ALREADY","SONY3_STARTEDx","SONY3_KEY"})
            check(Result.response(invalid)==Result.WAIT);
        // Disposable JVM-only test key. No Android or Mac credentials are read.
        KeyPairGenerator g=KeyPairGenerator.getInstance("RSA");g.initialize(2048);
        KeyPair temporary=g.generateKeyPair();
        var ctor=LocalIdentity.class.getDeclaredConstructor(KeyPair.class);
        ctor.setAccessible(true);
        LocalIdentity local=ctor.newInstance(temporary);
        AdbCrypto ref=AdbCrypto.loadAdbKeyPair(v->Base64.getEncoder().encodeToString(v),temporary);
        check(local.fingerprint().matches("[A-F0-9]{2}(:[A-F0-9]{2}){15}"));
        byte[] test=new byte[20];new SecureRandom().nextBytes(test);
        check(Arrays.equals(local.signAdbTokenPayload(test),ref.signAdbTokenPayload(test)));
        try{local.signAdbTokenPayload(new byte[19]);throw new AssertionError();}
        catch(SignatureException e){count++;}
        System.out.println(count+" verificações Java passaram no computador.");
    }
}
