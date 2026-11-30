package com.hitesh.usermanagementservice.exception;

import org.springframework.http.HttpStatus;

public class SocialAuthenticationException extends ApiException {

    public SocialAuthenticationException(String message) {
        super(HttpStatus.UNAUTHORIZED, message);
    }

    public SocialAuthenticationException(String message, Throwable cause) {
        super(HttpStatus.UNAUTHORIZED, message, cause);
    }
}
