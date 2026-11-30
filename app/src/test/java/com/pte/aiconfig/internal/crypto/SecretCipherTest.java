package com.pte.aiconfig.internal.crypto;

import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SecretCipherTest {

    private static final String MASTER = Base64.getEncoder().encodeToString(new byte[32]);
    private static final String OTHER_MASTER = Base64.getEncoder().encodeToString(filled(32, (byte) 7));
    private static final String KEY = "sk-test-provider-key-1a2b";

    private static byte[] filled(int length, byte value) {
        byte[] bytes = new byte[length];
        java.util.Arrays.fill(bytes, value);
        return bytes;
    }

    @Test
    void sealedValueOpensBackAndNeverContainsTheKey() {
        SecretCipher cipher = SecretCipher.fromBase64(MASTER);

        String sealed = cipher.encrypt(KEY);

        assertThat(sealed).doesNotContain(KEY);
        assertThat(cipher.decrypt(sealed)).isEqualTo(KEY);
    }

    @Test
    void theSameKeySealsDifferentlyEachTime() {
        SecretCipher cipher = SecretCipher.fromBase64(MASTER);

        assertThat(cipher.encrypt(KEY)).isNotEqualTo(cipher.encrypt(KEY));
    }

    @Test
    void aTamperedValueOrAnotherMasterKeyFailsWithoutEchoingAnything() {
        String sealed = SecretCipher.fromBase64(MASTER).encrypt(KEY);
        byte[] bytes = Base64.getDecoder().decode(sealed);
        bytes[bytes.length - 1] ^= 1;
        String tampered = Base64.getEncoder().encodeToString(bytes);

        assertThatThrownBy(() -> SecretCipher.fromBase64(MASTER).decrypt(tampered))
                .isInstanceOf(IllegalStateException.class).hasMessage("AI_SECRET_UNREADABLE");
        assertThatThrownBy(() -> SecretCipher.fromBase64(OTHER_MASTER).decrypt(sealed))
                .isInstanceOf(IllegalStateException.class).hasMessageNotContaining(KEY);
    }

    @Test
    void aMasterKeyThatIsNotThirtyTwoBytesOfBase64IsRefused() {
        assertThatThrownBy(() -> SecretCipher.fromBase64(Base64.getEncoder().encodeToString(new byte[16])))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("32 bytes");
        assertThatThrownBy(() -> SecretCipher.fromBase64("not base64 !!"))
                .isInstanceOf(IllegalStateException.class).hasMessageNotContaining("not base64");
    }
}
