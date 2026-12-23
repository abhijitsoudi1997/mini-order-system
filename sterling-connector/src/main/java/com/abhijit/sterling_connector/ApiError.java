package com.abhijit.sterling_connector;

import java.time.OffsetDateTime;

public record ApiError(OffsetDateTime timestamp, int status, String errorCode,
        String message, String api) {

}
