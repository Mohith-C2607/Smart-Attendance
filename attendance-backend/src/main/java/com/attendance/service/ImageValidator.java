package com.attendance.service;

import com.attendance.exception.ApiException;
import java.io.IOException;
import java.io.InputStream;
import org.springframework.web.multipart.MultipartFile;

/** NFR-SEC-09: check the real file signature and size, not the client-supplied content type. */
public final class ImageValidator {
    public static final long MAX_BYTES = 10L * 1024 * 1024;
    private ImageValidator() {}

    public static void require(MultipartFile f) {
        if (f == null || f.isEmpty()) throw ApiException.badRequest("Image file is missing or empty.");
        if (f.getSize() > MAX_BYTES) throw ApiException.badRequest("Image exceeds the 10 MB limit.");
        byte[] h;
        try (InputStream in = f.getInputStream()) {
            h = in.readNBytes(8);
        } catch (IOException e) {
            throw ApiException.badRequest("Image could not be read.");
        }
        boolean jpeg = h.length >= 3 && (h[0] & 0xFF) == 0xFF && (h[1] & 0xFF) == 0xD8 && (h[2] & 0xFF) == 0xFF;
        boolean png = h.length >= 8 && (h[0] & 0xFF) == 0x89 && h[1] == 'P' && h[2] == 'N' && h[3] == 'G'
                && h[4] == 0x0D && h[5] == 0x0A && h[6] == 0x1A && h[7] == 0x0A;
        if (!jpeg && !png) throw ApiException.badRequest("Only JPEG and PNG images are accepted.");
    }
}
