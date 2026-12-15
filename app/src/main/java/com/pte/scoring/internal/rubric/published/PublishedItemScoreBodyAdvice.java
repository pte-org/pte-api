package com.pte.scoring.internal.rubric.published;

import com.pte.scoring.internal.constant.RubricConstants;
import com.pte.scoring.internal.exception.RubricVersionException;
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

/** Anyone may call the public scoring path, so its body is bounded before it is parsed. */
@ControllerAdvice(assignableTypes = PublishedItemScoreController.class)
public class PublishedItemScoreBodyAdvice extends RequestBodyAdviceAdapter {

    @Override
    public boolean supports(MethodParameter parameter, Type targetType,
                            Class<? extends HttpMessageConverter<?>> converterType) {
        return targetType == PublishedItemScoreRequest.class;
    }

    @Override
    public HttpInputMessage beforeBodyRead(HttpInputMessage message, MethodParameter parameter, Type targetType,
                                          Class<? extends HttpMessageConverter<?>> converterType) throws IOException {
        byte[] body = message.getBody().readNBytes(RubricConstants.MAX_PUBLISHED_ITEMS_JSON_BYTES + 1);
        if (body.length > RubricConstants.MAX_PUBLISHED_ITEMS_JSON_BYTES) {
            throw new RubricVersionException(HttpStatus.PAYLOAD_TOO_LARGE, RubricConstants.RUBRIC_PARAMETERS_TOO_LARGE);
        }
        return new HttpInputMessage() {
            @Override public InputStream getBody() { return new ByteArrayInputStream(body); }
            @Override public HttpHeaders getHeaders() { return message.getHeaders(); }
        };
    }
}
