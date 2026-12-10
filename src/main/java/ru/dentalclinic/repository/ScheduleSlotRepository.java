package ru.dentalclinic.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ru.dentalclinic.entity.ScheduleSlot;
import java.time.LocalDateTime;
import java.util.List;

public interface ScheduleSlotRepository extends JpaRepository<ScheduleSlot, Long> {
    @EntityGraph(attributePaths = "doctor")
    List<ScheduleSlot> findByDoctor_IdAndStartsAtBetweenOrderByStartsAt(Long doctorId, LocalDateTime from, LocalDateTime to);
    @EntityGraph(attributePaths = "doctor")
    List<ScheduleSlot> findByDoctor_IdOrderByStartsAtDesc(Long doctorId);
    @EntityGraph(attributePaths = "doctor")
    List<ScheduleSlot> findAllByOrderByStartsAtDesc();
    @Query("select count(s) > 0 from ScheduleSlot s where s.doctor.id = :doctorId and s.startsAt < :endAt and s.endsAt > :startAt and s.id <> :id")
    boolean overlapsExcept(@Param("doctorId") Long doctorId, @Param("startAt") LocalDateTime startAt, @Param("endAt") LocalDateTime endAt, @Param("id") Long id);
    @Query("select s.doctor.id from ScheduleSlot s where s.id = :id")
    java.util.Optional<Long> findDoctorId(@Param("id") Long id);
    boolean existsByDoctor_IdAndStartsAt(Long doctorId, LocalDateTime startsAt);
    @Query("select count(s) > 0 from ScheduleSlot s where s.doctor.id = :doctorId and s.startsAt < :endAt and s.endsAt > :startAt")
    boolean overlaps(@Param("doctorId") Long doctorId, @Param("startAt") LocalDateTime startAt, @Param("endAt") LocalDateTime endAt);
}
