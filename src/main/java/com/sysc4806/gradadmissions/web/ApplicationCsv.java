package com.sysc4806.gradadmissions.web;

import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAccessor;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.sysc4806.gradadmissions.model.Application;
import com.sysc4806.gradadmissions.model.PersonalInfo;
import com.sysc4806.gradadmissions.model.Professor;

/** Writes the admin's applications list as CSV (RFC 4180), safe to open in a spreadsheet. */
final class ApplicationCsv {

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final String HEADER =
            "Id,First name,Last name,Email,Desired field,Preferred professors,Submitted,Status,Decided";

    private ApplicationCsv() {
    }

    static String write(List<Application> applications) {
        StringBuilder csv = new StringBuilder(HEADER).append("\r\n");
        for (Application app : applications) {
            PersonalInfo info = app.getPersonalInfo();
            csv.append(Stream.of(
                    String.valueOf(app.getId()),
                    info.getFirstName(),
                    info.getLastName(),
                    info.getEmail(),
                    app.getDesiredField() == null ? "" : app.getDesiredField().getName(),
                    app.getPreferredProfessors().stream().map(Professor::getName).collect(Collectors.joining("; ")),
                    format(app.getSubmittedAt()),
                    app.getStatus().name(),
                    format(app.getDecidedAt()))
                    .map(ApplicationCsv::cell)
                    .collect(Collectors.joining(","))).append("\r\n");
        }
        return csv.toString();
    }

    private static String format(TemporalAccessor time) {
        return time == null ? "" : DATE_TIME.format(time);
    }

    /** Quotes a value when needed, and stops a spreadsheet from running one that looks like a formula. */
    static String cell(String value) {
        if (value == null || value.isEmpty()) return "";
        if ("=+-@\t\r".indexOf(value.charAt(0)) >= 0) value = "'" + value;
        return value.matches("(?s).*[\",\r\n].*") ? '"' + value.replace("\"", "\"\"") + '"' : value;
    }
}
