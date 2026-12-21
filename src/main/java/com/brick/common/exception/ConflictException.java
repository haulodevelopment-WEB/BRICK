package com.brick.common.exception;

import lombok.Getter;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

@Getter
public class ConflictException extends ApiException {

    private final Map<String, String> fieldErrors;

    public ConflictException(String message) {
        super(message);
        this.fieldErrors = Collections.emptyMap();
    }

    public ConflictException(String message, Map<String, String> fieldErrors) {
        super(message);
        this.fieldErrors = fieldErrors == null
                ? Collections.emptyMap()
                : Collections.unmodifiableMap(new LinkedHashMap<>(fieldErrors));
    }
}
