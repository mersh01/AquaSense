package com.aquasense.onboarding.application;

public interface SmsSender {

    void send(String phoneE164, String messageBody);
}