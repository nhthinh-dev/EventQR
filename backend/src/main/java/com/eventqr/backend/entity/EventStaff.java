package com.eventqr.backend.entity;

import jakarta.persistence.*;
import lombok.*;

/**
 * Phân công ORGANIZER vào sự kiện: organizer chỉ xem/quét/check-in được sự kiện có dòng ở đây. Bảng riêng thay vì
 * {@code @ManyToMany} để tránh lỗi lazy / hashCode đệ quy của Lombok {@code @Data}.
 */
@Entity
@Table(name = "event_staff",
        uniqueConstraints = @UniqueConstraint(name = "uq_event_staff", columnNames = {"event_id", "user_id"}))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class EventStaff {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "event_id", nullable = false)
    private Event event;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;
}
