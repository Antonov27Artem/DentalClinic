package ru.dentalclinic.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.dentalclinic.entity.NotificationRead;
import java.util.Collection;
import java.util.List;

public interface NotificationReadRepository extends JpaRepository<NotificationRead, Long> {
    void deleteByAppointmentId(Long appointmentId);
    boolean existsByUsernameAndAppointmentId(String username, Long appointmentId);
    List<NotificationRead> findByUsernameAndAppointmentIdIn(String username, Collection<Long> appointmentIds);
}
