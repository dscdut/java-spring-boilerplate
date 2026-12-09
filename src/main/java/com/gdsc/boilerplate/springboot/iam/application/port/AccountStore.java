package com.gdsc.boilerplate.springboot.iam.application.port;

import com.gdsc.boilerplate.springboot.iam.domain.model.User;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface AccountStore {
    Optional<User> findById(Long id);

    Optional<User> findForDeletion(Long id);

    void delete(User user);

    Page<User> findAllByOrderByIdAsc(Pageable pageable);
}
