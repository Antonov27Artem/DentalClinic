package ru.dentalclinic.controller;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.dentalclinic.entity.Appointment;
import ru.dentalclinic.entity.NotificationRead;
import ru.dentalclinic.repository.AppointmentRepository;
import ru.dentalclinic.repository.NotificationReadRepository;
import ru.dentalclinic.repository.PatientRepository;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@RestController
public class NotificationController {
    private final AppointmentRepository appointments;
    private final PatientRepository patients;
    private final NotificationReadRepository reads;
    private final org.springframework.jdbc.core.JdbcTemplate jdbc;

    public NotificationController(AppointmentRepository appointments, PatientRepository patients,
                                  NotificationReadRepository reads, org.springframework.jdbc.core.JdbcTemplate jdbc) {
        this.appointments = appointments;
        this.patients = patients;
        this.reads = reads; this.jdbc=jdbc;
    }

    @Transactional(readOnly = true)
    @GetMapping("/notifications/data")
    public Map<String, Object> notifications(Authentication auth) {
        List<Appointment> items = visibleNotifications(auth);
        Set<Long> readIds = readIds(auth.getName(), items);
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");
        boolean patient = has(auth, "ROLE_PATIENT");
        boolean doctor = has(auth, "ROLE_DOCTOR");
        List<Map<String, Object>> result = items.stream().map(a -> {
            String who = patient ? a.getDoctor().getFullName() : a.getPatient().getFullName();
            String title = patient ? "Предстоящий приём" : (doctor ? "Предстоящий приём" : "Запись пациента");
            return Map.<String, Object>of(
                    "id", a.getId(),
                    "title", title,
                    "detail", who + " · " + a.getAppointmentDateTime().format(fmt),
                    "url", patient ? "/portal" : (doctor ? "/doctor/appointments" : "/reception"),
                    "unread", !readIds.contains(a.getId()));
        }).toList();
        long unreadCount = result.stream().filter(x -> Boolean.TRUE.equals(x.get("unread"))).count();
        return Map.of("items", result, "unreadCount", unreadCount);
    }

    @PostMapping("/notifications/read")
    @Transactional
    public Map<String, Object> markRead(Authentication auth) {
        lockAccount(auth);
        List<Appointment> items = visibleNotifications(auth);
        Set<Long> alreadyRead = readIds(auth.getName(), items);
        for (Appointment appointment : items) {
            if (!alreadyRead.contains(appointment.getId())) {
                reads.save(new NotificationRead(auth.getName(), appointment.getId()));
            }
        }
        return Map.of("success", true, "unreadCount", 0);
    }

    @PostMapping("/notifications/{id}/read")
    @Transactional
    public ResponseEntity<Map<String, Object>> markOne(@PathVariable Long id, Authentication auth) {
        lockAccount(auth);
        List<Appointment> items = visibleNotifications(auth);
        if (items.stream().noneMatch(a -> a.getId().equals(id))) {
            return ResponseEntity.notFound().build();
        }
        Set<Long> alreadyRead = new HashSet<>(readIds(auth.getName(), items));
        if (!alreadyRead.contains(id)) {
            reads.save(new NotificationRead(auth.getName(), id));
            alreadyRead.add(id);
        }
        long unread = items.stream().filter(a -> !alreadyRead.contains(a.getId())).count();
        return ResponseEntity.ok(Map.of("success", true, "unreadCount", unread));
    }

    @PostMapping("/notifications/clear")
    @Transactional
    public Map<String, Object> clear(Authentication auth) {
        lockAccount(auth);
        List<Appointment> items = currentNotifications(auth);
        if (!items.isEmpty()) {
            Map<Long, NotificationRead> existing = reads.findByUsernameAndAppointmentIdIn(auth.getName(),
                    items.stream().map(Appointment::getId).toList()).stream()
                    .collect(Collectors.toMap(NotificationRead::getAppointmentId, row -> row));
            for (Appointment appointment : items) {
                NotificationRead row = existing.get(appointment.getId());
                if (row == null) row = new NotificationRead(auth.getName(), appointment.getId());
                row.clear();
                reads.save(row);
            }
        }
        return Map.of("success", true, "unreadCount", 0);
    }

    private List<Appointment> visibleNotifications(Authentication auth) {
        List<Appointment> items = currentNotifications(auth);
        if (items.isEmpty()) return items;
        Set<Long> clearedIds = reads.findByUsernameAndAppointmentIdIn(auth.getName(),
                items.stream().map(Appointment::getId).toList()).stream()
                .filter(NotificationRead::isCleared).map(NotificationRead::getAppointmentId).collect(Collectors.toSet());
        return items.stream().filter(a -> !clearedIds.contains(a.getId())).toList();
    }

    private void lockAccount(Authentication auth) {
        if (auth == null || !auth.isAuthenticated() || jdbc.queryForList(
                "select username from users where username=? for update", String.class, auth.getName()).isEmpty()) {
            throw new AccessDeniedException("Требуется действующая учётная запись.");
        }
    }

    private List<Appointment> currentNotifications(Authentication auth) {
        if (auth == null || !auth.isAuthenticated()) throw new AccessDeniedException("Требуется авторизация.");
        LocalDateTime now = LocalDateTime.now();
        if (has(auth, "ROLE_PATIENT")) {
            var patient = patients.findByUsername(auth.getName()).orElse(null);
            return patient == null ? List.of() : appointments.findByPatientOrderByAppointmentDateTimeDesc(patient).stream()
                    .filter(a -> a.getAppointmentDateTime().isAfter(now) && "Запланирован".equals(a.getStatus()))
                    .sorted(Comparator.comparing(Appointment::getAppointmentDateTime))
                    .toList();
        }
        if (has(auth, "ROLE_DOCTOR")) {
            return appointments.findByDoctor_UsernameAndAppointmentDateTimeAfterAndStatusNotOrderByAppointmentDateTimeAsc(
                    auth.getName(), now, "Отменён").stream().filter(a -> "Запланирован".equals(a.getStatus())).toList();
        }
        return appointments.findByAppointmentDateTimeAfterAndStatusNotOrderByAppointmentDateTimeAsc(now, "Отменён")
                .stream().filter(a -> "Запланирован".equals(a.getStatus())).toList();
    }

    private Set<Long> readIds(String username, List<Appointment> items) {
        if (items.isEmpty()) return Set.of();
        List<Long> ids = items.stream().map(Appointment::getId).toList();
        return reads.findByUsernameAndAppointmentIdIn(username, ids).stream()
                .map(NotificationRead::getAppointmentId).collect(Collectors.toSet());
    }

    private boolean has(Authentication auth, String role) {
        return auth != null && auth.getAuthorities().stream().anyMatch(x -> role.equals(x.getAuthority()));
    }
}
