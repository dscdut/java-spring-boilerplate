package com.gdsc.boilerplate.springboot.iam.infrastructure.persistence;

import com.gdsc.boilerplate.springboot.iam.application.port.AccountWrites;
import com.gdsc.boilerplate.springboot.iam.domain.exception.WriteConflictException;
import com.gdsc.boilerplate.springboot.iam.domain.exception.DuplicateEmailException;
import com.gdsc.boilerplate.springboot.iam.domain.model.User;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Repository;

@Slf4j
@Repository
@RequiredArgsConstructor
public class AccountWriter implements AccountWrites {

    private final EntityManager entityManager;
    private final UserRepository userRepository;

    @Override
    public void checkEmail(String email) {
        checkEmail(email, null);
    }

    @Override
    public void checkEmail(String email, Long userId) {
        final boolean existsByEmail =
            userId == null
                ? userRepository.existsByEmail(email)
                : userRepository.existsByEmailAndIdNot(email, userId);

        if (existsByEmail) {
            log.warn("{} is already being used!", email);
            throw new DuplicateEmailException();
        }
    }

    @Override
    public User save(User user) {
        try {
            return userRepository.saveAndFlush(user);
        } catch (OptimisticLockingFailureException error) {
            throw new WriteConflictException(error);
        } catch (DataIntegrityViolationException error) {
            throw translateDataIntegrityViolation(error);
        }
    }

    @Override
    public User saveAndRefresh(User user) {
        User saved = save(user);
        // An overlapping write may have committed a change to a different field.
        try {
            entityManager.refresh(saved);
        } catch (EntityNotFoundException error) {
            throw new WriteConflictException(error);
        }
        return saved;
    }

    private RuntimeException translateDataIntegrityViolation(
        DataIntegrityViolationException error
    ) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (
                cause instanceof ConstraintViolationException violation &&
                User.EMAIL_UNIQUE_CONSTRAINT.equalsIgnoreCase(
                    violation.getConstraintName()
                )
            ) {
                return new DuplicateEmailException();
            }
        }
        log.error("Database constraint violation", error);
        return new IllegalStateException("Database constraint violation", error);
    }
}
