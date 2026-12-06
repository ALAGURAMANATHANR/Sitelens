package com.seoanalytics.client;

import java.util.Map;

import com.seoanalytics.exception.ApiException;
import com.seoanalytics.exception.ErrorCode;

/**
 * Provider/HTTP client failure. It is an {@link ApiException}, so provider problems are rendered
 * with the documented error codes without any raw exception reaching a controller.
 */
public class ClientException extends ApiException {

    public ClientException(ErrorCode code, String message) {
        super(code, message);
    }

    public ClientException(ErrorCode code, String message, Map<String, Object> details) {
        super(code, message, details);
    }

    public ClientException(ErrorCode code, String message, Throwable cause) {
        super(code, message, null, cause);
    }
}
