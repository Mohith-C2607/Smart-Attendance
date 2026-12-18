package com.attendance.service;

import com.attendance.config.AppProperties;
import com.attendance.exception.ApiException;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/** The only component that talks to attendance-ai (SRS 5.2). Never logs images or templates. */
@Service
public class AiClient {
    private static final Logger log = LoggerFactory.getLogger(AiClient.class);
    private static final long VERSION_TTL_MS = 60_000;

    public record Candidate(Long studentId, float[] template) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Quality(int imageIndex, int faceSizePx, double blurScore, double detScore) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Duplicate(Long studentId, double score) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record EnrollResult(float[] template, List<Quality> quality, List<Duplicate> duplicates, String modelVersion) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record AiBox(int x, int y, int w, int h) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record AiFace(AiBox box, Long studentId, double score, boolean matched, boolean flagged,
                         String flagReason, double detScore) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record RecognizeResult(List<AiFace> faces, int imageWidth, int imageHeight, double threshold,
                                  String modelVersion, int processingMs) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record DetectFace(AiBox box, double detScore) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record DetectResult(List<DetectFace> faces, int imageWidth, int imageHeight, int processingMs) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Health(String status, String modelVersion) {}

    private final RestClient client;
    private final ObjectMapper mapper;
    private final String key;
    private volatile String cachedVersion;
    private volatile long cachedAt;

    public AiClient(RestClient aiRestClient, ObjectMapper mapper, AppProperties props) {
        this.client = aiRestClient;
        this.mapper = mapper;
        this.key = props.ai().internalKey();
    }

    public EnrollResult enroll(List<byte[]> images, List<Candidate> existing, Double threshold) {
        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        int i = 0;
        for (byte[] img : images) body.add("images", file(img, "enroll-" + (i++) + ".jpg"));
        body.add("candidates", json(existing));
        if (threshold != null) body.add("threshold", threshold.toString());
        return post("/enroll", body, EnrollResult.class);
    }

    public RecognizeResult recognize(byte[] image, List<Candidate> candidates, Double threshold) {
        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("image", file(image, "scan.jpg"));
        body.add("candidates", json(candidates));
        if (threshold != null) body.add("threshold", threshold.toString());
        return post("/recognize", body, RecognizeResult.class);
    }

    public DetectResult detect(byte[] image) {
        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("image", file(image, "frame.jpg"));
        return post("/detect", body, DetectResult.class);
    }

    /** Current model version, cached for a minute; null when the AI service cannot be reached. */
    public String modelVersion() {
        long now = System.currentTimeMillis();
        if (cachedVersion != null && now - cachedAt < VERSION_TTL_MS) return cachedVersion;
        try {
            Health h = client.get().uri("/health").retrieve().body(Health.class);
            if (h != null && h.modelVersion() != null) {
                cachedVersion = h.modelVersion();
                cachedAt = now;
            }
        } catch (Exception e) {
            log.warn("AI health check failed: {}", e.getClass().getSimpleName());
        }
        return cachedVersion;
    }

    private <T> T post(String path, MultiValueMap<String, Object> body, Class<T> type) {
        try {
            T result = client.post().uri(path).header("X-Internal-Key", key)
                    .contentType(MediaType.MULTIPART_FORM_DATA).body(body).retrieve().body(type);
            if (result == null) throw ApiException.badGateway("Empty response from the recognition service.");
            return result;
        } catch (RestClientResponseException e) {
            throw translate(e);
        } catch (ResourceAccessException e) {
            throw ApiException.unavailable("The face recognition service is unavailable. "
                    + "You can still mark attendance manually.");
        }
    }

    private ApiException translate(RestClientResponseException e) {
        int status = e.getStatusCode().value();
        if (status == 422) {
            try {
                JsonNode n = mapper.readTree(e.getResponseBodyAsString());
                String code = n.path("error").asText("INVALID_IMAGE");
                String where = n.has("imageIndex") ? "Image " + (n.get("imageIndex").asInt() + 1) + ": " : "";
                return ApiException.unprocessable(where + humanize(code), code);
            } catch (Exception ignored) {
                return ApiException.unprocessable("The image was rejected.", "INVALID_IMAGE");
            }
        }
        log.error("AI service returned HTTP {}", status);   // body deliberately not logged
        if (status == 401) return ApiException.badGateway("Recognition service rejected the internal key (server misconfiguration).");
        return ApiException.badGateway("The recognition service returned an error.");
    }

    private static String humanize(String code) {
        return switch (code) {
            case "NO_FACE" -> "no face found.";
            case "MULTIPLE_FACES" -> "more than one face found; one person only.";
            case "FACE_TOO_SMALL" -> "face is too small; move closer.";
            case "IMAGE_TOO_BLURRY" -> "image is too blurry.";
            case "INCONSISTENT_IMAGES" -> "does not look like the same person as the other images.";
            case "INVALID_IMAGE" -> "not a valid JPEG or PNG image.";
            default -> "the image was rejected (" + code + ").";
        };
    }

    private String json(List<Candidate> list) {
        try {
            return mapper.writeValueAsString(list);
        } catch (Exception e) {
            throw new IllegalStateException("Could not serialise candidates.");
        }
    }

    private static ByteArrayResource file(byte[] data, String name) {
        return new ByteArrayResource(data) {
            @Override public String getFilename() { return name; }
        };
    }
}
