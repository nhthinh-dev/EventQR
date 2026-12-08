package com.eventqr.backend.repository;
import com.eventqr.backend.entity.Ticket;
import com.eventqr.backend.entity.enums.BookingStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface TicketRepository extends JpaRepository<Ticket, Long> {
    Optional<Ticket> findByTicketCode(String ticketCode);
    List<Ticket> findByBookingUserId(Long userId);
    boolean existsByTicketCode(String ticketCode);
    Optional<Ticket> findByBookingId(Long bookingId);

    /** Vé của tôi (chỉ booking CONFIRMED – vé đã hủy mềm "biến mất" như trước), kèm sự kiện trong 1 query. */
    @EntityGraph(attributePaths = "booking.event")
    List<Ticket> findByBookingUserIdAndBookingStatusOrderByIdAsc(Long userId, BookingStatus status);

    /** Tra vé TRONG PHẠM VI một sự kiện: vé của sự kiện khác và vé không tồn tại cho cùng kết quả (rỗng). */
    @EntityGraph(attributePaths = {"booking.user", "booking.event"})
    Optional<Ticket> findByTicketCodeAndBooking_Event_Id(String ticketCode, Long eventId);

    /** Danh sách khách của sự kiện trong 1 query (tránh N+1). */
    @EntityGraph(attributePaths = "booking.user")
    List<Ticket> findByBooking_Event_IdAndBooking_StatusOrderByIdAsc(Long eventId, BookingStatus status);
}
