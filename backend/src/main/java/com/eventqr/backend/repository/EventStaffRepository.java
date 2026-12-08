package com.eventqr.backend.repository;

import com.eventqr.backend.entity.Event;
import com.eventqr.backend.entity.EventStaff;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface EventStaffRepository extends JpaRepository<EventStaff, Long> {
    boolean existsByEventIdAndUserId(Long eventId, Long userId);

    @Query("select s.event from EventStaff s where s.user.id = :userId order by s.event.startTime desc, s.event.id desc")
    List<Event> findEventsOfStaff(@Param("userId") Long userId);

    @Query("select s.user.id from EventStaff s where s.event.id = :eventId order by s.user.id")
    List<Long> findStaffIds(@Param("eventId") Long eventId);

    @Modifying(flushAutomatically = true)
    @Query("delete from EventStaff s where s.event.id = :eventId")
    void deleteByEventId(@Param("eventId") Long eventId);
}
