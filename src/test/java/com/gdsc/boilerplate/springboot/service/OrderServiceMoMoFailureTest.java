package com.gdsc.boilerplate.springboot.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.gdsc.boilerplate.springboot.dto.request.CreateOrderRequest;
import com.gdsc.boilerplate.springboot.exceptions.PaymentGatewayException;
import com.gdsc.boilerplate.springboot.model.Order;
import com.gdsc.boilerplate.springboot.model.PaymentMethod;
import com.gdsc.boilerplate.springboot.model.User;
import com.gdsc.boilerplate.springboot.payment.momo.config.MoMoPaymentConfiguration.MoMoGateway;
import com.gdsc.boilerplate.springboot.repository.OrderRepository;
import com.gdsc.boilerplate.springboot.repository.PaymentMethodRepository;
import java.io.IOException;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class OrderServiceMoMoFailureTest {
  @Test
  void persistsRecoveryIntentBeforeAmbiguousCreateFailure() throws Exception {
    OrderRepository orders = mock(OrderRepository.class);
    PaymentMethodRepository methods = mock(PaymentMethodRepository.class);
    UserService users = mock(UserService.class);
    MoMoGateway gateway = mock(MoMoGateway.class);
    when(users.findById(2L)).thenReturn(new User());
    when(methods.findById(3L)).thenReturn(Optional.of(PaymentMethod.builder().id(3L).name("MOMO").build()));
    when(orders.saveAndFlush(any(Order.class))).thenAnswer(invocation -> {
      Order saved = invocation.getArgument(0);
      saved.setId(11L);
      return saved;
    });
    when(gateway.create(any(), any(), anyLong())).thenThrow(new IOException("reply lost"));
    var service = new OrderServiceImpl(orders, methods, users, gateway);

    assertThatThrownBy(() -> service.createOrder(2L, request()))
        .isInstanceOf(PaymentGatewayException.class)
        .extracting(ex -> ((PaymentGatewayException) ex).getLocalOrderId()).isEqualTo(11L);
    verify(orders).saveAndFlush(argThat(order -> order.getPaymentOrderId() != null));
    verify(gateway).create(any(), any(), anyLong());
  }

  @Test
  void rejectsCashBeforePersistingOrCallingGateway() throws Exception {
    OrderRepository orders = mock(OrderRepository.class);
    PaymentMethodRepository methods = mock(PaymentMethodRepository.class);
    MoMoGateway gateway = mock(MoMoGateway.class);
    when(methods.findById(3L)).thenReturn(Optional.of(PaymentMethod.builder().id(3L).name("CASH").build()));
    var service = new OrderServiceImpl(orders, methods, mock(UserService.class), gateway);

    assertThatThrownBy(() -> service.createOrder(2L, request())).isInstanceOf(ResponseStatusException.class);
    verify(orders, never()).saveAndFlush(any());
    verifyNoInteractions(gateway);
  }


  @Test
  void rejectsAmountsOutsideMoMoLimitsBeforeDatabaseOrGateway() throws Exception {
    OrderRepository orders = mock(OrderRepository.class);
    PaymentMethodRepository methods = mock(PaymentMethodRepository.class);
    UserService users = mock(UserService.class);
    MoMoGateway gateway = mock(MoMoGateway.class);
    var service = new OrderServiceImpl(orders, methods, users, gateway);
    CreateOrderRequest request = new CreateOrderRequest("Test", "123", 999L, "VND", 3L);

    assertThatThrownBy(() -> service.createOrder(2L, request)).isInstanceOf(ResponseStatusException.class);
    verifyNoInteractions(orders, methods, users, gateway);
  }

  private static CreateOrderRequest request() {
    return new CreateOrderRequest("Test", "123", 50000L, "VND", 3L);
  }
}
