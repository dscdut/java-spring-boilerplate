package com.gdsc.boilerplate.springboot.repository;

import com.gdsc.boilerplate.springboot.model.Order;
import com.gdsc.boilerplate.springboot.model.enums.PaymentStatus;
import jakarta.transaction.Transactional;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrderRepository extends JpaRepository<Order, Long> {
    Optional<Order> findByIdAndUser_Id(Long id, Long userId);

    @Query(
        "select o.paymentStatus from Order o where o.id = :id and o.user.id = :userId"
    )
    Optional<PaymentStatus> findPaymentStatusByIdAndUser_Id(
        @Param("id") Long id,
        @Param("userId") Long userId
    );

    @Modifying(clearAutomatically = true)
    @Transactional
    @Query(
        "delete from Order o where o.id = :id and o.user.id = :userId and o.paymentStatus = :status"
    )
    int removeDeclinedIntent(
        @Param("id") Long id,
        @Param("userId") Long userId,
        @Param("status") PaymentStatus status
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Transactional
    @Query(
        "update Order o set o.paymentStatus = :paid where o.id = :id and o.user.id = :userId and o.paymentStatus <> :paid"
    )
    int markPaidIfUnpaid(
        @Param("id") Long id,
        @Param("userId") Long userId,
        @Param("paid") PaymentStatus paid
    );
}
