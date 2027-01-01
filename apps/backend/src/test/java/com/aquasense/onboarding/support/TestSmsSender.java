package com.aquasense.onboarding.support;

import com.aquasense.onboarding.application.SmsSender;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
@Primary
@Profile("test")
public class TestSmsSender implements SmsSender {

    private static final Pattern CODE = Pattern.compile("code is (\\d{6})");
    private static final Pattern DIGITS = Pattern.compile("(\\d{6})");

    private static volatile String lastCode;
    private static volatile String lastMessage;

    @Override
    public void send(String phoneE164, String messageBody) {
        lastMessage = messageBody;
        Matcher matcher = CODE.matcher(messageBody);
        if (matcher.find()) {
            lastCode = matcher.group(1);
            return;
        }
        Matcher digits = DIGITS.matcher(messageBody);
        if (digits.find()) {
            lastCode = digits.group(1);
        }
    }

    public static String lastCode() {
        return lastCode;
    }

    public static String lastMessage() {
        return lastMessage;
    }
}