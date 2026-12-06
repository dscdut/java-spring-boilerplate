package com.gdsc.boilerplate.springboot.account.persistence;

import com.gdsc.boilerplate.springboot.account.model.AccountWriteConflictException;
import com.gdsc.boilerplate.springboot.account.model.EmailAlreadyExistsException;
import com.gdsc.boilerplate.springboot.account.model.User;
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
public class AccountWriter {

    private final EntityManager entityManager;
    private final UserRepository userRepository;

    public void checkEmail(String email) {
        checkEmail(email, null);
    }

    public void checkEmail(String email, Long userId) {
        final boolean existsByEmail =
            userId == null
                ? userRepository.existsByEmail(email)
                : userRepository.existsByEmailAndIdNot(email, userId);

        if (existsByEmail) {
            log.warn("{} is already being used!", email);
            throw new EmailAlreadyExistsException();
        }
    }

    public User save(User user) {
        try {
            return userRepository.saveAndFlush(user);
        } catch (OptimisticLockingFailureException error) {
            throw new AccountWriteConflictException(error);
        } catch (DataIntegrityViolationException error) {
            throw translateDataIntegrityViolation(error);
        }
    }

    public User saveAndRefresh(User user) {
        User saved = save(user);
        // An overlapping write may have committed a change to a different field.
        try {
            entityManager.refresh(saved);
        } catch (EntityNotFoundException error) {
            throw new AccountWriteConflictException(error);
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
                return new EmailAlreadyExistsException();
            }
        }
        log.error("Database constraint violation", error);
        return new IllegalStateException("Database constraint violation", error);
    }
}
