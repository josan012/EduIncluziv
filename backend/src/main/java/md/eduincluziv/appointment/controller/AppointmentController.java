package md.eduincluziv.appointment.controller;

import java.net.URI;
import java.time.LocalDate;
import java.util.UUID;
import jakarta.validation.Valid;
import md.eduincluziv.appointment.dto.AppointmentCreationResponse;
import md.eduincluziv.appointment.dto.AppointmentResponse;
import md.eduincluziv.appointment.dto.CreateAppointmentRequest;
import md.eduincluziv.appointment.dto.UpdateAppointmentRequest;
import md.eduincluziv.appointment.service.AppointmentService;
import md.eduincluziv.security.AuthenticatedUser;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/appointments")
public class AppointmentController {

    private final AppointmentService appointments;

    public AppointmentController(AppointmentService appointments) {
        this.appointments = appointments;
    }

    @PostMapping
    public ResponseEntity<AppointmentCreationResponse> create(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @RequestBody CreateAppointmentRequest request) {
        AppointmentCreationResponse created = appointments.create(actor, request);
        return ResponseEntity.created(URI.create("/api/v1/appointments/" + created.firstAppointment().id()))
                .body(created);
    }

    @GetMapping("/daily")
    public Page<AppointmentResponse> daily(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(defaultValue = "false") boolean includeCancelled,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "100") int size) {
        return appointments.daily(actor, date, includeCancelled, page, size);
    }

    @GetMapping("/weekly")
    public Page<AppointmentResponse> weekly(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate weekOf,
            @RequestParam(defaultValue = "false") boolean includeCancelled,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "100") int size) {
        return appointments.weekly(actor, weekOf, includeCancelled, page, size);
    }

    @GetMapping("/upcoming")
    public Page<AppointmentResponse> upcoming(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @RequestParam(defaultValue = "30") int days,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        return appointments.upcoming(actor, days, page, size);
    }

    @GetMapping
    public Page<AppointmentResponse> interval(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(defaultValue = "false") boolean includeCancelled,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        return appointments.interval(actor, fromDate, toDate, includeCancelled, page, size);
    }

    @GetMapping("/{appointmentId}")
    public AppointmentResponse get(@AuthenticationPrincipal AuthenticatedUser actor,
                                   @PathVariable UUID appointmentId) {
        return appointments.get(actor, appointmentId);
    }

    @PutMapping("/{appointmentId}")
    public AppointmentResponse update(@AuthenticationPrincipal AuthenticatedUser actor,
                                      @PathVariable UUID appointmentId,
                                      @Valid @RequestBody UpdateAppointmentRequest request) {
        return appointments.update(actor, appointmentId, request);
    }

    @PostMapping("/{appointmentId}/cancel")
    public ResponseEntity<Void> cancel(@AuthenticationPrincipal AuthenticatedUser actor,
                                       @PathVariable UUID appointmentId) {
        appointments.cancel(actor, appointmentId);
        return ResponseEntity.noContent().build();
    }
}
