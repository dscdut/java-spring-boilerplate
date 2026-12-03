package com.gdsc.boilerplate.springboot.payment.momo.config;

import com.gdsc.boilerplate.springboot.payment.momo.enums.RequestType;
import com.gdsc.boilerplate.springboot.payment.momo.models.PaymentResponse;
import com.gdsc.boilerplate.springboot.payment.momo.models.QueryStatusTransactionResponse;
import com.gdsc.boilerplate.springboot.payment.momo.processor.CreateOrderMoMo;
import com.gdsc.boilerplate.springboot.payment.momo.processor.QueryTransactionStatus;
import java.net.URI;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;

@Configuration
@ConditionalOnProperty(
    prefix = "payment.momo",
    name = "enabled",
    havingValue = "true"
)
@EnableConfigurationProperties(MoMoProperties.class)
public class MoMoPaymentConfiguration {

    @Bean
    MoMoGateway momoGateway(MoMoProperties properties) {
        if (
            !StringUtils.hasText(properties.getBaseUrl()) ||
            !StringUtils.hasText(properties.getPartnerCode()) ||
            !StringUtils.hasText(properties.getAccessKey()) ||
            !StringUtils.hasText(properties.getSecretKey()) ||
            !StringUtils.hasText(properties.getReturnUrl()) ||
            !StringUtils.hasText(properties.getNotifyUrl())
        ) {
            throw new IllegalStateException(
                "MoMo is enabled but required payment.momo settings are missing"
            );
        }
        validateUrl(properties.getBaseUrl(), "base-url", true);
        validateUrl(properties.getNotifyUrl(), "notify-url", true);
        validateUrl(properties.getReturnUrl(), "return-url", false);
        var endpoints = new MoMoEndpoint(
            properties.getBaseUrl().replaceFirst("/+$", ""),
            "/v2/gateway/api/create",
            null,
            "/v2/gateway/api/query",
            null,
            null,
            null,
            null,
            null
        );
        var partner = new PartnerInfo(
            properties.getPartnerCode(),
            properties.getAccessKey(),
            properties.getSecretKey(),
            properties.getReturnUrl(),
            properties.getNotifyUrl(),
            properties.getOrderInfo()
        );
        var env = new Environment(endpoints, partner, "configured");
        return new MoMoGateway(
            env,
            new com.gdsc.boilerplate.springboot.payment.momo.shared.utils.Execute(
                properties.getConnectTimeout(),
                properties.getReadTimeout()
            )
        );
    }

    private static void validateUrl(
        String value,
        String property,
        boolean webOnly
    ) {
        try {
            URI uri = URI.create(value);
            if (
                uri.isAbsolute() &&
                (!webOnly ||
                    (uri.getHost() != null &&
                        uri.getUserInfo() == null &&
                        ("https".equalsIgnoreCase(uri.getScheme()) ||
                            "http".equalsIgnoreCase(uri.getScheme()))))
            ) {
                return;
            }
        } catch (IllegalArgumentException ignored) {
            // Report the setting name without logging a merchant URL or its credentials.
        }
        throw new IllegalStateException("Invalid payment.momo." + property);
    }

    public static class MoMoGateway {

        private final Environment environment;
        private final com.gdsc.boilerplate.springboot.payment.momo.shared.utils.Execute execute;

        public MoMoGateway(
            Environment environment,
            com.gdsc.boilerplate.springboot.payment.momo.shared.utils.Execute execute
        ) {
            this.environment = environment;
            this.execute = execute;
        }

        public String partnerCode() {
            return environment.getPartnerInfo().getPartnerCode();
        }

        public PaymentResponse create(
            String orderId,
            String requestId,
            long amount
        ) throws Exception {
            return CreateOrderMoMo.process(
                environment,
                orderId,
                requestId,
                Long.toString(amount),
                environment.getPartnerInfo().getOrderInfo(),
                environment.getPartnerInfo().getReturnUrl(),
                environment.getPartnerInfo().getNotifyUrl(),
                "",
                RequestType.CAPTURE_WALLET,
                true,
                execute
            );
        }

        public QueryStatusTransactionResponse query(
            String orderId,
            String requestId
        ) throws Exception {
            return QueryTransactionStatus.process(
                environment,
                orderId,
                requestId,
                execute
            );
        }
    }
}
