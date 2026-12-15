package com.idverify.common.crypto;

/**
 * Port interface for the existing D'Amo encryption module.
 * The actual D'Amo native/library implementation is assumed to be provided externally.
 */
public interface DamoCryptoModule {

    String encrypt(String plainText);

    String decrypt(String cipherText);

    byte[] encryptBytes(byte[] plainBytes);

    byte[] decryptBytes(byte[] cipherBytes);
}
