package com.example.plimap.global.external.instagram;

public class InstagramClientException extends RuntimeException {

    public InstagramClientException(String message) {
        super(message);
    }

    public InstagramClientException(String message, Throwable cause) {
        super(message, cause);
    }
}
