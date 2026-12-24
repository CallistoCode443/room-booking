package io.github.callistocode443.roombooking.report;

import io.github.callistocode443.roombooking.common.exception.ApiException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import org.springframework.http.HttpStatus;

record ReportPeriod(Instant start, Instant end, long workingSeconds) {
    static ReportPeriod of(LocalDate from, LocalDate to, ZoneId zone) {
        if (from.isAfter(to) || from.getYear() < 1 || to.getYear() > 9999) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_REPORT_PERIOD",
                    "Укажите даты с 0001 по 9999 год в хронологическом порядке.");
        }
        long days = ChronoUnit.DAYS.between(from, to) + 1;
        return new ReportPeriod(from.atStartOfDay(zone).toInstant(),
                to.plusDays(1).atStartOfDay(zone).toInstant(), days * 14 * 3600);
    }
}
