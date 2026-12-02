package com.holidaybooking.backend.payment.domain;

public interface SandboxCallbackAuthenticator {
    String sign(String timestamp, byte[] body);

    boolean verify(String timestamp, byte[] body, String signature);
}
