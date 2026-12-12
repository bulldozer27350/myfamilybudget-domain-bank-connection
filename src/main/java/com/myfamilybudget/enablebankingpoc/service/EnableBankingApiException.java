package com.myfamilybudget.enablebankingpoc.service;

public class EnableBankingApiException extends RuntimeException {

    private final Integer statusCode;

    public EnableBankingApiException(String message, Throwable cause) {
        this(message, cause, null);
    }

    public EnableBankingApiException(String message, Throwable cause, Integer statusCode) {
        super(message, cause);
        this.statusCode = statusCode;
    }

    public Integer getStatusCode() {
        return statusCode;
    }
}
