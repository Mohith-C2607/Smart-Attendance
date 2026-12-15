package com.attendance.service;

import com.attendance.config.AppProperties;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import org.springframework.beans.factory.annotation.Autowired;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/** NFR-SEC-04: AES-256-GCM, key from TEMPLATE_KEY (Base64, 32 bytes), bound to the student id as AAD. */
@Component
public class TemplateCrypto {
    private static final int IV_LEN = 12;
    private static final int TAG_BITS = 128;
    private final SecretKeySpec key;
    private final SecureRandom random = new SecureRandom();

    @Autowired
    public TemplateCrypto(AppProperties props) {
        this(props.templateKey());
    }

    public TemplateCrypto(String base64Key) {
        byte[] raw;
        try {
            raw = Base64.getDecoder().decode(base64Key == null ? "" : base64Key.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("TEMPLATE_KEY must be Base64 (generate with: openssl rand -base64 32).");
        }
        if (raw.length != 32) throw new IllegalStateException("TEMPLATE_KEY must decode to exactly 32 bytes.");
        this.key = new SecretKeySpec(raw, "AES");
    }

    public byte[] encrypt(float[] template, long studentId) {
        ByteBuffer plain = ByteBuffer.allocate(template.length * 4).order(ByteOrder.LITTLE_ENDIAN);
        for (float v : template) plain.putFloat(v);
        byte[] iv = new byte[IV_LEN];
        random.nextBytes(iv);
        try {
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            c.updateAAD(aad(studentId));
            byte[] ct = c.doFinal(plain.array());
            return ByteBuffer.allocate(IV_LEN + ct.length).put(iv).put(ct).array();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Template encryption failed.", e);
        }
    }

    public float[] decrypt(byte[] blob, long studentId) {
        try {
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, blob, 0, IV_LEN));
            c.updateAAD(aad(studentId));
            byte[] plain = c.doFinal(blob, IV_LEN, blob.length - IV_LEN);
            ByteBuffer buf = ByteBuffer.wrap(plain).order(ByteOrder.LITTLE_ENDIAN);
            float[] out = new float[plain.length / 4];
            for (int i = 0; i < out.length; i++) out[i] = buf.getFloat();
            return out;
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Template could not be decrypted (wrong key or tampered data).");
        }
    }

    private static byte[] aad(long studentId) {
        return ByteBuffer.allocate(8).putLong(studentId).array();
    }
}
