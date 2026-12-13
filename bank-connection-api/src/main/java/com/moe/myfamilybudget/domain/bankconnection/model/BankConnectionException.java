package com.moe.myfamilybudget.domain.bankconnection.model;

/**
 * Exception métier/technique levée lors des échanges avec Enable Banking
 * (Control Panel ou API bancaire) ou de la gestion des identifiants locaux.
 */
public class BankConnectionException extends RuntimeException {

    private final Integer statusCode;

    public BankConnectionException(String message) {
        this(message, null, null);
    }

    public BankConnectionException(String message, Throwable cause) {
        this(message, cause, null);
    }

    public BankConnectionException(String message, Throwable cause, Integer statusCode) {
        super(message, cause);
        this.statusCode = statusCode;
    }

    public Integer getStatusCode() {
        return statusCode;
    }
}
