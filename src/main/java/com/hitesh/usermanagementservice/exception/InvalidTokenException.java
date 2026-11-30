package com.hitesh.usermanagementservice.exception;

import org.springframework.http.HttpStatus;

public class InvalidTokenException extends ApiException {

    public InvalidTokenException(String message) {
        super(HttpStatus.BAD_REQUEST, message);
    }
}
