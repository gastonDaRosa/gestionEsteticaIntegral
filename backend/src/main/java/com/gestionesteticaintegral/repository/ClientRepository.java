package com.gestionesteticaintegral.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import jakarta.persistence.LockModeType;

import com.gestionesteticaintegral.domain.Client;
import com.gestionesteticaintegral.domain.User;

public interface ClientRepository extends JpaRepository<Client, UUID> {
    @Query(value = """
            select c.* from clients c join users u on c.user_id = u.id
            where strpos(lower(concat_ws(' ', c.first_name, c.last_name)), :text) > 0
                or strpos(lower(u.email_access), :text) > 0
                or strpos(regexp_replace(u.phone, '[^0-9]', '', 'g'), cast(:digits as text)) > 0
                or strpos(regexp_replace(u.phone, '[^0-9]', '', 'g'), cast(:alternate as text)) > 0
            order by c.first_name, c.last_name, c.id
            """, nativeQuery = true)
    java.util.List<Client> searchForBooking(String text, String digits, String alternate,
            org.springframework.data.domain.Pageable pageable);

    org.springframework.data.domain.Page<Client> findByFirstNameContainingIgnoreCase(String name, org.springframework.data.domain.Pageable pageable);

    Optional<Client> findByUser(User user);

    Optional<Client> findByUserId(UUID userId);

    java.util.List<Client> findByUserIdIn(java.util.Collection<UUID> userIds);

    /** Serializes autonomous requests and retries from the same client. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Client c where c.id = :clientId")
    Optional<Client> lockById(UUID clientId);
}
