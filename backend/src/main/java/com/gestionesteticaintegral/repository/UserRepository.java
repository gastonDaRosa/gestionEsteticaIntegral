package com.gestionesteticaintegral.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.gestionesteticaintegral.domain.User;

public interface UserRepository extends JpaRepository<User, UUID> {
    org.springframework.data.domain.Page<User> findByRole(com.gestionesteticaintegral.domain.Role role, org.springframework.data.domain.Pageable pageable);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select u from User u order by u.id")
    java.util.List<User> lockAccounts();

    Optional<User> findByEmailAccess(String emailAccess);

    Optional<User> findByPhone(String phone);

    boolean existsByPhone(String phone);

    @org.springframework.data.jpa.repository.Query(value = """
            select exists(select 1 from users
                where regexp_replace(phone, '[^0-9]', '', 'g') in (:digits, cast(:alternate as text)))
            """, nativeQuery = true)
    boolean existsByBookingPhoneDigits(String digits, String alternate);
}
