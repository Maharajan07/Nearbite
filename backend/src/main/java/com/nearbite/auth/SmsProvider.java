package com.nearbite.auth;

public interface SmsProvider {
    void sendOtp(String phone, String otp);
}
