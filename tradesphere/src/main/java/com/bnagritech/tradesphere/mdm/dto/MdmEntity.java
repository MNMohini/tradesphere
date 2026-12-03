package com.bnagritech.tradesphere.mdm.dto;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Locale;

/** The master data that can be uploaded in bulk. */
public enum MdmEntity {
    OUTLET,
    USER,
    PRODUCT,
    BEAT,
    DISTRIBUTOR,
    WAREHOUSE;

    public static MdmEntity parse(String value) {
        if (value != null) {
            try {
                return valueOf(value.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ignored) {
                // handled below
            }
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Unknown entity: " + value + ". Use only OUTLET, USER, PRODUCT, BEAT, DISTRIBUTOR and WAREHOUSE.");
    }
}
