package com.idverify.session;

import com.idverify.exception.CryptoException;
import com.idverify.exception.ErrorCode;
import com.idverify.exception.InvalidRequestException;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.MGF1ParameterSpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.OAEPParameterSpec;
import javax.crypto.spec.PSource;
import org.springframework.stereotype.Component;

/**
 * Wraps a session key with the web's RSA public key using RSA-OAEP (SHA-256 digest, MGF1 with SHA-256).
 * The parameters are pinned explicitly because the JCE default for "OAEPWithSHA-256AndMGF1Padding" uses MGF1/SHA-1.
 */
@Component
public class WebPublicKeyCipher {

    private static final String TRANSFORMATION = "RSA/ECB/OAEPPadding";
    static final OAEPParameterSpec OAEP_SHA256 = new OAEPParameterSpec(
            "SHA-256", "MGF1", MGF1ParameterSpec.SHA256, PSource.PSpecified.DEFAULT);

    private final WebSessionProperties properties;

    public WebPublicKeyCipher(WebSessionProperties properties) {
        this.properties = properties;
    }

    public RSAPublicKey parse(String base64X509) {
        PublicKey publicKey;
        try {
            byte[] der = Base64.getDecoder().decode(base64X509);
            publicKey = KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(der));
        } catch (IllegalArgumentException | GeneralSecurityException ex) {
            throw new InvalidRequestException(ErrorCode.INVALID_WEB_PUBLIC_KEY, "webPublicKey is not a Base64 X.509 RSA key.");
        }
        RSAPublicKey rsaKey = (RSAPublicKey) publicKey;
        if (rsaKey.getModulus().bitLength() < properties.getMinRsaKeyBits()) {
            throw new InvalidRequestException(ErrorCode.INVALID_WEB_PUBLIC_KEY,
                    "webPublicKey must be at least " + properties.getMinRsaKeyBits() + " bits.");
        }
        return rsaKey;
    }

    public byte[] wrap(RSAPublicKey publicKey, byte[] sessionKey) {
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, publicKey, OAEP_SHA256);
            return cipher.doFinal(sessionKey);
        } catch (GeneralSecurityException ex) {
            throw new CryptoException(ErrorCode.CRYPTO_ENCRYPT_FAILED, "Session key wrapping failed.", ex);
        }
    }
}
