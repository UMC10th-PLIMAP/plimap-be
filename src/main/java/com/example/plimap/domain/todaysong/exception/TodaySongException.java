package com.example.plimap.domain.todaysong.exception;

import com.example.plimap.global.apiPayload.exception.BusinessException;

public class TodaySongException extends BusinessException {

    public TodaySongException(TodaySongErrorCode errorCode) {
        super(errorCode);
    }
}
