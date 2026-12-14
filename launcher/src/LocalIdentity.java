package io.github.mrjallas.cecvolume;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import com.tananaev.adblib.AdbCrypto;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.Base64;
import java.util.Locale;

/** A dedicated, non-exportable identity. Pairing is only offered by a foreground button. */
final class LocalIdentity extends AdbCrypto {
    private static final String ALIAS="volume_sony_tcl_v1";
    private final PrivateKey key;
    private final AdbCrypto publicPart;
    private LocalIdentity(KeyPair pair) {
        key=pair.getPrivate();
        publicPart=AdbCrypto.loadAdbKeyPair(bytes->Base64.getEncoder().encodeToString(bytes),pair);
    }
    static synchronized LocalIdentity load(boolean create) throws Exception {
        KeyStore store=KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        if(!store.containsAlias(ALIAS)){
            if(!create)return null;
            KeyPairGenerator g=KeyPairGenerator.getInstance("RSA","AndroidKeyStore");
            g.initialize(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_SIGN)
                    .setKeySize(2048).setDigests(KeyProperties.DIGEST_NONE,KeyProperties.DIGEST_SHA256)
                    .setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1).build());
            return new LocalIdentity(g.generateKeyPair());
        }
        return new LocalIdentity(new KeyPair(store.getCertificate(ALIAS).getPublicKey(),
                (PrivateKey)store.getKey(ALIAS,null)));
    }
    @Override public byte[] signAdbTokenPayload(byte[] token)throws GeneralSecurityException{
        if(token==null||token.length!=20)throw new SignatureException();
        // adblib supplies the SHA-1 digest as required by the classic ADB protocol.
        // The Keystore handles the RSA operation and PKCS#1 padding internally.
        Signature signer=Signature.getInstance("NONEwithRSA");
        signer.initSign(key);
        signer.update(new byte[]{0x30,0x21,0x30,0x09,0x06,0x05,0x2b,0x0e,0x03,0x02,0x1a,0x05,0x00,0x04,0x14});
        signer.update(token);
        return signer.sign();
    }
    @Override public byte[] getAdbPublicKeyPayload()throws IOException{
        String encoded=new String(publicPart.getAdbPublicKeyPayload(),StandardCharsets.US_ASCII);
        return (encoded.substring(0,encoded.indexOf(' '))+" VolumeSony@TCL\0").getBytes(StandardCharsets.US_ASCII);
    }
    String fingerprint()throws Exception{
        String payload=new String(getAdbPublicKeyPayload(),StandardCharsets.US_ASCII);
        byte[] pub=Base64.getDecoder().decode(payload.substring(0,payload.indexOf(' ')));
        // The Android confirmation dialog uses the MD5 representation for display only.
        StringBuilder text=new StringBuilder();
        for(byte b:MessageDigest.getInstance("MD5").digest(pub)){
            if(text.length()>0)text.append(':');
            text.append(String.format(Locale.ROOT,"%02X",b&255));
        }
        return text.toString();
    }
}
