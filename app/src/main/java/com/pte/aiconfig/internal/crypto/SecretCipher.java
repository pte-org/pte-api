package com.pte.aiconfig.internal.crypto;

import com.pte.aiconfig.internal.constant.AiConfigConstants;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * AES-256-GCM for provider keys: a fresh 12-byte IV per value, stored as {@code base64(iv | ciphertext+tag)}. GCM
 * authenticates the value, so a tampered ciphertext or the wrong master key fails instead of returning garbage.
 */
public final class SecretCipher {

    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final String ALGORITHM = "AES";
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;

    private final SecretKeySpec key;
    private final SecureRandom random = new SecureRandom();

    private SecretCipher(byte[] keyBytes) {
        this.key = new SecretKeySpec(keyBytes, ALGORITHM);
    }

    /** @throws IllegalStateException when the master key is not base64 of exactly 32 bytes (the key is not echoed) */
    public static SecretCipher fromBase64(String masterKey) {
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(masterKey.strip());
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException(AiConfigConstants.MASTER_KEY_INVALID);
        }
        if (bytes.length != AiConfigConstants.MASTER_KEY_BYTES) {
            throw new IllegalStateException(AiConfigConstants.MASTER_KEY_INVALID);
        }
        return new SecretCipher(bytes);
    }

    public String encrypt(String plain) {
        byte[] iv = new byte[IV_BYTES];
        random.nextBytes(iv);
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            byte[] sealed = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(ByteBuffer.allocate(IV_BYTES + sealed.length).put(iv).put(sealed).array());
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException(AiConfigConstants.SECRET_UNREADABLE);
        }
    }

    /** @throws IllegalStateException when the value was tampered with or sealed under another master key */
    public String decrypt(String stored) {
        try {
            byte[] all = Base64.getDecoder().decode(stored);
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, all, 0, IV_BYTES));
            return new String(cipher.doFinal(all, IV_BYTES, all.length - IV_BYTES), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException ex) {
            throw new IllegalStateException(AiConfigConstants.SECRET_UNREADABLE);
        }
    }
}
