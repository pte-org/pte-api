package com.pte.reporting.internal.controller;

import com.pte.reporting.internal.formula.FormulaConstants;
import com.pte.reporting.internal.formula.version.SkillFormulaException;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.RequestBodyAdviceAdapter;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Type;

/** Bounds the raw body before it is parsed: one of these endpoints needs no sign-in. */
@ControllerAdvice(assignableTypes = {SkillFormulaVersionController.class, ActiveSkillFormulaController.class})
public class SkillFormulaBodyLimitAdvice extends RequestBodyAdviceAdapter {

    @Override
    public boolean supports(MethodParameter parameter, Type targetType,
                            Class<? extends HttpMessageConverter<?>> converterType) {
        return true;
    }

    @Override
    public HttpInputMessage beforeBodyRead(HttpInputMessage message, MethodParameter parameter, Type targetType,
                                           Class<? extends HttpMessageConverter<?>> converterType) throws IOException {
        byte[] body = message.getBody().readNBytes(FormulaConstants.MAX_REQUEST_BYTES + 1);
        if (body.length > FormulaConstants.MAX_REQUEST_BYTES) {
            throw new SkillFormulaException(HttpStatus.PAYLOAD_TOO_LARGE, FormulaConstants.REQUEST_TOO_LARGE);
        }
        return new HttpInputMessage() {
            @Override
            public InputStream getBody() {
                return new ByteArrayInputStream(body);
            }

            @Override
            public HttpHeaders getHeaders() {
                return message.getHeaders();
            }
        };
    }
}
