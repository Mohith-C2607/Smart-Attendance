package com.attendance.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Base64;
import java.util.Random;
import org.junit.jupiter.api.Test;

class TemplateCryptoTest {
    private static String key(int seed) {
        byte[] k = new byte[32];
        new Random(seed).nextBytes(k);
        return Base64.getEncoder().encodeToString(k);
    }

    private static float[] vec() {
        float[] v = new float[512];
        Random r = new Random(1);
        for (int i = 0; i < v.length; i++) v[i] = r.nextFloat() - 0.5f;
        return v;
    }

    @Test
    void roundTrip() {
        TemplateCrypto c = new TemplateCrypto(key(1));
        float[] v = vec();
        assertThat(c.decrypt(c.encrypt(v, 7L), 7L)).containsExactly(v);
    }

    @Test
    void sameInputGivesDifferentCiphertext() {
        TemplateCrypto c = new TemplateCrypto(key(1));
        assertThat(c.encrypt(vec(), 7L)).isNotEqualTo(c.encrypt(vec(), 7L));
    }

    @Test
    void rejectsOtherStudentWrongKeyAndTampering() {
        TemplateCrypto c = new TemplateCrypto(key(1));
        byte[] blob = c.encrypt(vec(), 7L);
        assertThatThrownBy(() -> c.decrypt(blob, 8L)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new TemplateCrypto(key(2)).decrypt(blob, 7L)).isInstanceOf(IllegalStateException.class);
        blob[blob.length - 1] ^= 1;
        assertThatThrownBy(() -> c.decrypt(blob, 7L)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void rejectsBadKeys() {
        assertThatThrownBy(() -> new TemplateCrypto("not base64!!")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new TemplateCrypto(Base64.getEncoder().encodeToString(new byte[16])))
                .isInstanceOf(IllegalStateException.class);
    }
}
