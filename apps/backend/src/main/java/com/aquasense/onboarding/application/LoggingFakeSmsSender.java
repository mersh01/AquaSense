package com.aquasense.onboarding.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "aquasense.onboarding.sms.provider", havingValue = "fake", matchIfMissing = true)
public class LoggingFakeSmsSender implements SmsSender {

    private static final Logger log = LoggerFactory.getLogger(LoggingFakeSmsSender.class);

    private final boolean logVerificationCode;

    public LoggingFakeSmsSender(
            @Value("${aquasense.onboarding.sms.fake.log-verification-code:false}")
                    boolean logVerificationCode) {
        this.logVerificationCode = logVerificationCode;
    }

    @Override
    public void send(String phoneE164, String messageBody) {
        if (logVerificationCode && messageBody != null) {
            var matcher = java.util.regex.Pattern.compile("\\b(\\d{4,8})\\b").matcher(messageBody);
            if (matcher.find()) {
                log.info("DEV SMS to {} — verification code: {}", phoneE164, matcher.group(1));
                return;
            }
        }
        log.info("SMS dispatched to {} (body not logged)", phoneE164);
    }
}