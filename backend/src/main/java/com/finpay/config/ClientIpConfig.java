package com.finpay.config;

import com.finpay.util.RequestUtil;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Makes the audit/transaction IP follow the same proxy-trust rule as the rate limiter. */
@Component
public class ClientIpConfig {

    private final boolean trustForwardedFor;

    public ClientIpConfig(@Value("${finpay.rate-limit.trust-forwarded-for:false}") boolean trustForwardedFor) {
        this.trustForwardedFor = trustForwardedFor;
    }

    @PostConstruct
    void apply() {
        RequestUtil.setTrustForwardedFor(trustForwardedFor);
    }
}
