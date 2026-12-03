package com.gdsc.boilerplate.springboot.payment.momo.processor;

import com.gdsc.boilerplate.springboot.payment.momo.config.Environment;
import com.gdsc.boilerplate.springboot.payment.momo.constants.Parameter;
import com.gdsc.boilerplate.springboot.payment.momo.enums.Language;
import com.gdsc.boilerplate.springboot.payment.momo.enums.RequestType;
import com.gdsc.boilerplate.springboot.payment.momo.exception.MoMoException;
import com.gdsc.boilerplate.springboot.payment.momo.models.HttpResponse;
import com.gdsc.boilerplate.springboot.payment.momo.models.PaymentRequest;
import com.gdsc.boilerplate.springboot.payment.momo.models.PaymentResponse;
import com.gdsc.boilerplate.springboot.payment.momo.shared.utils.Encoder;
import lombok.extern.slf4j.Slf4j;

/**
 * @author hainguyen
 * Documention: https://developers.momo.vn
 */
@Slf4j
public class CreateOrderMoMo
    extends AbstractProcess<PaymentRequest, PaymentResponse>
{

    public CreateOrderMoMo(Environment environment) {
        super(environment);
    }

    public CreateOrderMoMo(
        Environment environment,
        com.gdsc.boilerplate.springboot.payment.momo.shared.utils.Execute execute
    ) {
        super(environment, execute);
    }

    /**
     * Capture MoMo Process on Payment Gateway
     *
     * @param amount
     * @param extraData
     * @param orderInfo
     * @param env       name of the environment (dev or prod)
     * @param orderId   unique order ID in MoMo system
     * @param requestId request ID
     * @param returnURL URL to redirect customer
     * @param notifyURL URL for MoMo to return transaction status to merchant
     * @return PaymentResponse
     **/

    public static PaymentResponse process(
        Environment env,
        String orderId,
        String requestId,
        String amount,
        String orderInfo,
        String returnURL,
        String notifyURL,
        String extraData,
        RequestType requestType,
        Boolean autoCapture
    ) throws Exception {
        return process(
            env,
            orderId,
            requestId,
            amount,
            orderInfo,
            returnURL,
            notifyURL,
            extraData,
            requestType,
            autoCapture,
            new com.gdsc.boilerplate.springboot.payment.momo.shared.utils.Execute()
        );
    }

    public static PaymentResponse process(
        Environment env,
        String orderId,
        String requestId,
        String amount,
        String orderInfo,
        String returnURL,
        String notifyURL,
        String extraData,
        RequestType requestType,
        Boolean autoCapture,
        com.gdsc.boilerplate.springboot.payment.momo.shared.utils.Execute execute
    ) throws Exception {
        try {
            CreateOrderMoMo processor = new CreateOrderMoMo(env, execute);
            return processor.execute(
                processor.createPaymentCreationRequest(
                    orderId,
                    requestId,
                    amount,
                    orderInfo,
                    returnURL,
                    notifyURL,
                    extraData,
                    requestType,
                    autoCapture
                )
            );
        } catch (Exception exception) {
            log.warn("MoMo create request could not be completed");
            return null;
        }
    }

    @Override
    public PaymentResponse execute(
        PaymentRequest request
    ) throws MoMoException {
        try {
            String payload = getGson().toJson(request, PaymentRequest.class);

            HttpResponse response = execute.sendToMoMo(
                environment.getMomoEndpoint().getCreateUrl(),
                payload
            );

            if (response.status() < 200 || response.status() >= 300) {
                throw new MoMoException(
                    "MoMo create returned a non-success HTTP status"
                );
            }

            PaymentResponse captureMoMoResponse = getGson().fromJson(
                response.data(),
                PaymentResponse.class
            );
            return captureMoMoResponse;
        } catch (Exception exception) {
            log.warn("MoMo create response was invalid");
            throw new IllegalArgumentException(
                "Invalid params capture MoMo Request"
            );
        }
    }

    /**
     * @param orderId
     * @param requestId
     * @param amount
     * @param orderInfo
     * @param returnUrl
     * @param notifyUrl
     * @param extraData
     * @return
     */
    public PaymentRequest createPaymentCreationRequest(
        String orderId,
        String requestId,
        String amount,
        String orderInfo,
        String returnUrl,
        String notifyUrl,
        String extraData,
        RequestType requestType,
        Boolean autoCapture
    ) {
        try {
            String requestRawData = new StringBuilder()
                .append(Parameter.ACCESS_KEY)
                .append("=")
                .append(partnerInfo.getAccessKey())
                .append("&")
                .append(Parameter.AMOUNT)
                .append("=")
                .append(amount)
                .append("&")
                .append(Parameter.EXTRA_DATA)
                .append("=")
                .append(extraData)
                .append("&")
                .append(Parameter.IPN_URL)
                .append("=")
                .append(notifyUrl)
                .append("&")
                .append(Parameter.ORDER_ID)
                .append("=")
                .append(orderId)
                .append("&")
                .append(Parameter.ORDER_INFO)
                .append("=")
                .append(orderInfo)
                .append("&")
                .append(Parameter.PARTNER_CODE)
                .append("=")
                .append(partnerInfo.getPartnerCode())
                .append("&")
                .append(Parameter.REDIRECT_URL)
                .append("=")
                .append(returnUrl)
                .append("&")
                .append(Parameter.REQUEST_ID)
                .append("=")
                .append(requestId)
                .append("&")
                .append(Parameter.REQUEST_TYPE)
                .append("=")
                .append(requestType.getRequestType())
                .toString();

            String signRequest = Encoder.signHmacSHA256(
                requestRawData,
                partnerInfo.getSecretKey()
            );

            return new PaymentRequest(
                partnerInfo.getPartnerCode(),
                orderId,
                requestId,
                Language.EN,
                orderInfo,
                Long.valueOf(amount),
                null,
                null,
                requestType,
                returnUrl,
                notifyUrl,
                null,
                extraData,
                null,
                autoCapture,
                null,
                signRequest
            );
        } catch (Exception e) {
            log.error("[PaymentRequest] " + e);
        }

        return null;
    }
}
