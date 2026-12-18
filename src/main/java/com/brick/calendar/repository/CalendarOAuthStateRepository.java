package com.brick.calendar.repository;

import com.brick.calendar.entity.CalendarOAuthState;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface CalendarOAuthStateRepository extends JpaRepository<CalendarOAuthState, UUID> {
    Optional<CalendarOAuthState> findByStateToken(String stateToken);
    void deleteByExpiresAtBefore(Instant cutoff);
}
