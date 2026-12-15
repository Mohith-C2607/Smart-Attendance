package com.attendance.exception;

import org.springframework.http.HttpStatus;

public class ApiException extends RuntimeException {
    private final HttpStatus status;
    private final String code;

    public ApiException(HttpStatus status, String message, String code) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public HttpStatus getStatus() { return status; }
    public String getCode() { return code; }

    public static ApiException badRequest(String m) { return new ApiException(HttpStatus.BAD_REQUEST, m, null); }
    public static ApiException notFound(String m) { return new ApiException(HttpStatus.NOT_FOUND, m, null); }
    public static ApiException forbidden(String m) { return new ApiException(HttpStatus.FORBIDDEN, m, null); }
    public static ApiException conflict(String m, String code) { return new ApiException(HttpStatus.CONFLICT, m, code); }
    public static ApiException unprocessable(String m, String code) { return new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, m, code); }
    public static ApiException unavailable(String m) { return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, m, "AI_UNAVAILABLE"); }
    public static ApiException badGateway(String m) { return new ApiException(HttpStatus.BAD_GATEWAY, m, "AI_ERROR"); }
}
