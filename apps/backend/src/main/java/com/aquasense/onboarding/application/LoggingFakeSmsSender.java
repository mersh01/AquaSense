package com.aquasense.onboarding.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "aquasense.onboarding.sms.provider", havingValue = "fake", matchIfMissing = true)
public class LoggingFakeSmsSender implements SmsSender {

    private static final Logger log = LoggerFactory.getLogger(LoggingFakeSmsSender.class);

    @Override
    public void send(String phoneE164, String messageBody) {
        log.info("SMS dispatched to {} (body not logged)", phoneE164);
    }
}