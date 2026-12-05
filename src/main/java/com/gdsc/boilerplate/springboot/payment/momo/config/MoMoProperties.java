package com.gdsc.boilerplate.springboot.payment.momo.config;

import com.gdsc.boilerplate.springboot.payment.momo.enums.Language;
import com.gdsc.boilerplate.springboot.payment.momo.enums.RequestType;
import java.time.Duration;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "payment.momo")
public class MoMoProperties {

    private boolean enabled = false;
    private String baseUrl;
    private String createPath = "/v2/gateway/api/create";
    private String queryPath = "/v2/gateway/api/query";
    private String partnerCode;
    private String accessKey;
    private String secretKey;
    private String returnUrl;
    private String notifyUrl;
    private String orderInfo = "Order payment";
    private String methodName = "MOMO";
    private String supportedCurrency = "VND";
    private long minAmount = 1_000L;
    private long maxAmount = 50_000_000L;
    private RequestType requestType = RequestType.CAPTURE_WALLET;
    private boolean autoCapture = true;
    private Language language = Language.EN;
    private Duration connectTimeout = Duration.ofSeconds(5);
    private Duration readTimeout = Duration.ofSeconds(30);
}
