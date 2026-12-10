package ru.dentalclinic.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "notification_reads", uniqueConstraints =
        @UniqueConstraint(name = "uk_notification_read_user_appointment", columnNames = {"username", "appointment_id"}))
public class NotificationRead {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String username;

    @Column(name = "appointment_id", nullable = false)
    private Long appointmentId;

    @Column(name = "read_at", nullable = false)
    private LocalDateTime readAt = LocalDateTime.now();

    @Column(name = "cleared", columnDefinition = "boolean default false")
    private Boolean cleared = false;

    protected NotificationRead() { }

    public NotificationRead(String username, Long appointmentId) {
        this.username = username;
        this.appointmentId = appointmentId;
        this.readAt = LocalDateTime.now();
    }

    public boolean isCleared() { return Boolean.TRUE.equals(cleared); }
    public void clear() { cleared = true; }

    public Long getId() { return id; }
    public String getUsername() { return username; }
    public Long getAppointmentId() { return appointmentId; }
    public LocalDateTime getReadAt() { return readAt; }
}
