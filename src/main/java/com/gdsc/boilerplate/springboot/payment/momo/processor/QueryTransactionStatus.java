package com.gdsc.boilerplate.springboot.payment.momo.processor;

import com.gdsc.boilerplate.springboot.payment.momo.config.Environment;
import com.gdsc.boilerplate.springboot.payment.momo.constants.Parameter;
import com.gdsc.boilerplate.springboot.payment.momo.enums.Language;
import com.gdsc.boilerplate.springboot.payment.momo.exception.MoMoException;
import com.gdsc.boilerplate.springboot.payment.momo.models.HttpResponse;
import com.gdsc.boilerplate.springboot.payment.momo.models.QueryStatusTransactionRequest;
import com.gdsc.boilerplate.springboot.payment.momo.models.QueryStatusTransactionResponse;
import com.gdsc.boilerplate.springboot.payment.momo.shared.utils.Encoder;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class QueryTransactionStatus
    extends AbstractProcess<
        QueryStatusTransactionRequest,
        QueryStatusTransactionResponse
    >
{

    public QueryTransactionStatus(Environment environment) {
        super(environment);
    }

    public QueryTransactionStatus(
        Environment environment,
        com.gdsc.boilerplate.springboot.payment.momo.shared.utils.Execute execute
    ) {
        super(environment, execute);
    }

    public static QueryStatusTransactionResponse process(
        Environment env,
        String orderId,
        String requestId
    ) throws Exception {
        return process(
            env,
            orderId,
            requestId,
            new com.gdsc.boilerplate.springboot.payment.momo.shared.utils.Execute()
        );
    }

    public static QueryStatusTransactionResponse process(
        Environment env,
        String orderId,
        String requestId,
        com.gdsc.boilerplate.springboot.payment.momo.shared.utils.Execute execute
    ) throws Exception {
        try {
            QueryTransactionStatus processor = new QueryTransactionStatus(
                env,
                execute
            );
            return processor.execute(
                processor.createQueryTransactionRequest(orderId, requestId)
            );
        } catch (Exception exception) {
            log.warn("MoMo status query could not be completed");
            return null;
        }
    }

    @Override
    public QueryStatusTransactionResponse execute(
        QueryStatusTransactionRequest request
    ) throws MoMoException {
        try {
            String payload = getGson().toJson(
                request,
                QueryStatusTransactionRequest.class
            );

            HttpResponse response = execute.sendToMoMo(
                environment.getMomoEndpoint().getQueryUrl(),
                payload
            );

            if (response.status() < 200 || response.status() >= 300) {
                throw new MoMoException(
                    "MoMo query returned a non-success HTTP status"
                );
            }

            QueryStatusTransactionResponse queryStatusTransactionResponse =
                getGson().fromJson(
                    response.data(),
                    QueryStatusTransactionResponse.class
                );
            return queryStatusTransactionResponse;
        } catch (Exception exception) {
            log.warn("MoMo status response was invalid");
            throw new IllegalArgumentException(
                "Invalid params capture MoMo Request"
            );
        }
    }

    public QueryStatusTransactionRequest createQueryTransactionRequest(
        String orderId,
        String requestId
    ) {
        try {
            String requestRawData = new StringBuilder()
                .append(Parameter.ACCESS_KEY)
                .append("=")
                .append(partnerInfo.getAccessKey())
                .append("&")
                .append(Parameter.ORDER_ID)
                .append("=")
                .append(orderId)
                .append("&")
                .append(Parameter.PARTNER_CODE)
                .append("=")
                .append(partnerInfo.getPartnerCode())
                .append("&")
                .append(Parameter.REQUEST_ID)
                .append("=")
                .append(requestId)
                .toString();

            String signRequest = Encoder.signHmacSHA256(
                requestRawData,
                partnerInfo.getSecretKey()
            );

            return new QueryStatusTransactionRequest(
                partnerInfo.getPartnerCode(),
                orderId,
                requestId,
                Language.EN,
                signRequest
            );
        } catch (Exception e) {
            log.error("[QueryTransactionRequest] " + e);
        }

        return null;
    }
}
