package com.abhijit.sterling_connector;

import java.time.OffsetDateTime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalExceptionHandler {
	
	private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);
	
    // Sterling rejected the request -> 422 (the request was understood but can't be processed)
	@ExceptionHandler(SterlingApiException.class)
	public ResponseEntity<ApiError> handleSterlingError(SterlingApiException e){
		return build(422, e.getErrorCode(), e.getErrorDescription(), e.getApiName());
	}
	
    // Sterling down -> 503, Sterling too slow -> 504
	@ExceptionHandler(SterlingUnavailableException.class)
	public ResponseEntity<ApiError> handleSterlingUnavailable(SterlingUnavailableException e){
		
		int status = e.isTimeout() ? 504 : 503;
		String code = e.isTimeout() ? "STERLING TIMEOUT" : "STERLING UNAVAILABLE";
		
		return build(status, code, e.getMessage(), e.getApiName());
	}
	
    // Bad JSON from the caller -> 400
	@ExceptionHandler(HttpMessageNotReadableException.class)
	public ResponseEntity<ApiError> handleSterlingError(HttpMessageNotReadableException e){
		return build(400, "INVALID REQUEST", "Request body is missing or not valid JSON", null);
	}

    // Anything else -> 500, without leaking internals to the caller
	@ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleUnexpected(Exception e) {
        log.error("Unexpected error", e);
        return build(500, "INTERNAL_ERROR", "Unexpected error, see server logs", null);
    }
	
	private ResponseEntity<ApiError> build(int status, String code, String message, String api) {
        return ResponseEntity.status(status)
                .body(new ApiError(OffsetDateTime.now(), status, code, message, api));
    }
	
    // Caller sent invalid input (e.g. not XML, wrong root element) -> 400
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiError> handleBadInput(IllegalArgumentException e) {
        return build(400, "INVALID_REQUEST", e.getMessage(), null);
    }
}
