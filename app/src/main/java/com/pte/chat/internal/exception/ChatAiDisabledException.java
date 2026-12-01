package com.pte.chat.internal.exception;

import com.pte.chat.internal.constant.ChatConstants;
import com.pte.shared.exception.DomainException;
import org.springframework.http.HttpStatus;

public class ChatAiDisabledException extends DomainException {

    public ChatAiDisabledException() {
        super(HttpStatus.SERVICE_UNAVAILABLE, ChatConstants.ERR_AI_DISABLED, null,
                "AI chat is temporarily unavailable. Please try again later.");
    }
}
