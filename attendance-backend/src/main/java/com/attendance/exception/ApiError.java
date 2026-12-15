package com.attendance.exception;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;

/** The single error shape of the API: { status, message, timestamp } (+ optional code). */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiError(int status, String message, Instant timestamp, String code) {
    public static ApiError of(int status, String message, String code) {
        return new ApiError(status, message, Instant.now(), code);
    }
}
