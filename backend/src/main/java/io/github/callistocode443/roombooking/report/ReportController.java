package io.github.callistocode443.roombooking.report;

import io.github.callistocode443.roombooking.booking.BookingReport;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/reports")
@RequiredArgsConstructor
@SecurityRequirement(name = "access")
class ReportController {
    private final Clock clock;
    private final BookingReport bookings;
    private final ReportService reports;

    @GetMapping("/bookings")
    BookingReport.Results bookings(@RequestParam LocalDate from, @RequestParam LocalDate to,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        var period = ReportPeriod.of(from, to, clock.getZone());
        return bookings.list(period.start(), period.end(), page, size);
    }

    @GetMapping("/rooms")
    List<ReportService.RoomUsage> rooms(@RequestParam LocalDate from, @RequestParam LocalDate to) {
        return reports.rooms(ReportPeriod.of(from, to, clock.getZone()));
    }

    @GetMapping("/utilization")
    List<ReportService.Utilization> utilization(@RequestParam LocalDate from, @RequestParam LocalDate to) {
        return reports.utilization(ReportPeriod.of(from, to, clock.getZone()));
    }

    @GetMapping("/cancellations")
    ReportService.Cancellations cancellations(@RequestParam LocalDate from, @RequestParam LocalDate to) {
        return reports.cancellations(ReportPeriod.of(from, to, clock.getZone()));
    }

    @GetMapping("/users")
    List<ReportService.Activity> users(@RequestParam LocalDate from, @RequestParam LocalDate to) {
        return reports.users(ReportPeriod.of(from, to, clock.getZone()));
    }
}
