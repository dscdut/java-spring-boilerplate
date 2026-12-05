package com.gdsc.boilerplate.springboot.service;

import com.gdsc.boilerplate.springboot.dto.request.CreateOrderRequest;
import com.gdsc.boilerplate.springboot.dto.response.CreateOrderResponse;
import com.gdsc.boilerplate.springboot.dto.response.OrderInfoResponse;
import com.gdsc.boilerplate.springboot.dto.response.PaymentStatusResponse;
import com.gdsc.boilerplate.springboot.exceptions.NotFoundException;
import com.gdsc.boilerplate.springboot.exceptions.OrderIdNotExistsException;
import com.gdsc.boilerplate.springboot.exceptions.PaymentGatewayException;
import com.gdsc.boilerplate.springboot.mapper.order.OrderMapper;
import com.gdsc.boilerplate.springboot.model.Order;
import com.gdsc.boilerplate.springboot.model.PaymentMethod;
import com.gdsc.boilerplate.springboot.model.enums.PaymentStatus;
import com.gdsc.boilerplate.springboot.payment.momo.config.MoMoPaymentConfiguration.MoMoGateway;
import com.gdsc.boilerplate.springboot.payment.momo.models.PaymentResponse;
import com.gdsc.boilerplate.springboot.payment.momo.models.QueryStatusTransactionResponse;
import com.gdsc.boilerplate.springboot.repository.OrderRepository;
import com.gdsc.boilerplate.springboot.repository.PaymentMethodRepository;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

@Service
@ConditionalOnProperty(
    prefix = "payment.momo",
    name = "enabled",
    havingValue = "true"
)
public class OrderServiceImpl implements OrderService {

    private final OrderRepository orderRepository;
    private final PaymentMethodRepository paymentMethodRepository;
    private final UserService userService;
    private final MoMoGateway momoGateway;

    public OrderServiceImpl(
        OrderRepository orderRepository,
        PaymentMethodRepository paymentMethodRepository,
        UserService userService,
        MoMoGateway momoGateway
    ) {
        this.orderRepository = orderRepository;
        this.paymentMethodRepository = paymentMethodRepository;
        this.userService = userService;
        this.momoGateway = momoGateway;
    }

    @Override
    public CreateOrderResponse createOrder(
        Long userId,
        CreateOrderRequest request
    ) throws Exception {
        if (
            request.amount() == null ||
            request.amount() < 1_000 ||
            request.amount() > 50_000_000 ||
            !"VND".equals(request.currency())
        ) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Invalid payment amount or currency"
            );
        }
        var user = userService.findById(userId);
        PaymentMethod method = paymentMethodRepository
            .findById(request.paymentMethodId())
            .orElseThrow(() ->
                new NotFoundException("Payment method not found")
            );
        if (
            !"MOMO".equalsIgnoreCase(method.getName())
        ) throw new ResponseStatusException(
            HttpStatus.BAD_REQUEST,
            "Only MoMo payment is supported"
        );
        String providerId = UUID.randomUUID().toString();
        Order pending = savePending(request, user, method, providerId);
        String requestId = UUID.randomUUID().toString();
        PaymentResponse response;
        try {
            response = momoGateway.create(
                providerId,
                requestId,
                request.amount()
            );
        } catch (Exception e) {
            throw new PaymentGatewayException(pending.getId());
        }
        if (
            response != null &&
            requestId.equals(response.requestId()) &&
            providerId.equals(response.orderId()) &&
            momoGateway.partnerCode().equals(response.partnerCode()) &&
            request.amount().equals(response.amount()) &&
            Integer.valueOf(0).equals(response.resultCode()) &&
            StringUtils.hasText(response.payUrl())
        ) {
            return OrderMapper.INSTANCE.toCreateOrderResponse(
                pending,
                response.payUrl()
            );
        }
        if (
            response != null &&
            requestId.equals(response.requestId()) &&
            providerId.equals(response.orderId()) &&
            momoGateway.partnerCode().equals(response.partnerCode()) &&
            request.amount().equals(response.amount()) &&
            isFinalDecline(response.resultCode())
        ) {
            if (
                orderRepository.removeDeclinedIntent(
                    pending.getId(),
                    userId,
                    PaymentStatus.UNPAID
                ) == 0
            ) {
                throw new PaymentGatewayException(pending.getId());
            }
            throw new PaymentGatewayException();
        }
        throw new PaymentGatewayException(pending.getId());
    }

    @Override
    public OrderInfoResponse getOrderById(Long orderId, Long userId) {
        return OrderMapper.INSTANCE.toOrderInfoResponse(
            findOwned(orderId, userId)
        );
    }

    @Override
    public PaymentStatusResponse updateStatusOrder(
        Long orderId,
        Long userId
    ) throws Exception {
        Order order = findOwned(orderId, userId);
        if (
            order.getPaymentStatus() == PaymentStatus.PAID
        ) return OrderMapper.INSTANCE.toPaymentStatusResponse(order);
        String providerId = order.getPaymentOrderId();
        // Older releases sent every payment method to MoMo and persisted its transaction ID.
        if (!StringUtils.hasText(providerId)) {
            throw new PaymentGatewayException();
        }
        String requestId = UUID.randomUUID().toString();
        QueryStatusTransactionResponse response;
        try {
            response = momoGateway.query(providerId, requestId);
        } catch (Exception e) {
            throw new PaymentGatewayException();
        }
        if (
            response == null ||
            !requestId.equals(response.requestId()) ||
            !providerId.equals(response.orderId()) ||
            !momoGateway.partnerCode().equals(response.partnerCode()) ||
            response.resultCode() == null ||
            response.amount() == null ||
            !order.getAmount().equals(response.amount())
        ) {
            throw new PaymentGatewayException();
        }
        int resultCode = response.resultCode();
        if (isPaid(resultCode)) {
            orderRepository.markPaidIfUnpaid(
                orderId,
                userId,
                PaymentStatus.PAID
            );
        } else if (!isPending(resultCode) && !isFinalDecline(resultCode)) {
            throw new PaymentGatewayException();
        }
        return new PaymentStatusResponse(
            orderRepository
                .findPaymentStatusByIdAndUser_Id(orderId, userId)
                .orElseThrow(OrderIdNotExistsException::new)
                .toString()
        );
    }

    private static boolean isPaid(int code) {
        return code == 0 || code == 9000;
    }

    private static boolean isPending(int code) {
        return code == 1000 || code == 7000 || code == 7002;
    }

    private static boolean isFinalDecline(Integer code) {
        return code != null && ((code >= 1001 && code <= 1007) || code == 1017);
    }

    private Order findOwned(Long orderId, Long userId) {
        return orderRepository
            .findByIdAndUser_Id(orderId, userId)
            .orElseThrow(OrderIdNotExistsException::new);
    }

    private Order savePending(
        CreateOrderRequest request,
        com.gdsc.boilerplate.springboot.model.User user,
        PaymentMethod method,
        String providerId
    ) {
        Order order = new Order();
        order.setUser(user);
        order.setPaymentMethod(method);
        order.setCurrency(request.currency());
        order.setCustomerName(request.customerName());
        order.setCustomerPhone(request.customerPhone());
        order.setAmount(request.amount());
        order.setPaymentOrderId(providerId);
        order.setPaymentStatus(PaymentStatus.UNPAID);
        return orderRepository.saveAndFlush(order);
    }
}
