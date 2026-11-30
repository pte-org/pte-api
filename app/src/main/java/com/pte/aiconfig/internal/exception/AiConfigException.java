package com.pte.aiconfig.internal.exception;

import com.pte.shared.exception.DomainException;
import org.springframework.http.HttpStatus;

/** Every refusal of the AI configuration API; the code comes from {@code AiConfigConstants}. */
public class AiConfigException extends DomainException {

    public AiConfigException(HttpStatus status, String code) {
        super(status, code);
    }

    public AiConfigException(HttpStatus status, String code, Object data) {
        super(status, code, data);
    }
}
