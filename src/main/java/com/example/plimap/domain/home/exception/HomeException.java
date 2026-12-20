package com.example.plimap.domain.home.exception;

import com.example.plimap.global.apiPayload.exception.BusinessException;

public class HomeException extends BusinessException {
    public HomeException(HomeErrorCode errorCode) {
        super(errorCode);
    }
}
