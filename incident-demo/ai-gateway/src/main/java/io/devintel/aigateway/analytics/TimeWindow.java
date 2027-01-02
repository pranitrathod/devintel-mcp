package io.devintel.aigateway.analytics;

import java.time.*;
import java.util.regex.Pattern;

public record TimeWindow(Instant start, Instant end, ZoneId zone) {
    private static final String TIME = "(\\d{1,2})(?::(\\d{2}))? *(am|pm)?";
    private static final Pattern RANGE = Pattern.compile("\\b(?:between|from) +" + TIME + " *(?:and|to) +" + TIME + "\\b");
    private static final Pattern LAST = Pattern.compile("\\b(?:last|past) +(\\d{1,4}|one|an?) +(minutes?|hours?|days?)\\b");
    private static final Pattern DATE = Pattern.compile("\\b\\d{4}-\\d{2}-\\d{2}\\b");

    public static TimeWindow parse(String question, Clock clock) {
        var now = ZonedDateTime.now(clock);
        var range = RANGE.matcher(question);
        var last = LAST.matcher(question);
        var date = DATE.matcher(question);
        String residual = RANGE.matcher(question).replaceAll(" ");
        residual = LAST.matcher(residual).replaceAll(" ");
        residual = DATE.matcher(residual).replaceAll(" ").replace("5xx", "");
        if (residual.matches(".*[0-9].*") || RANGE.matcher(question).results().count() > 1
                || LAST.matcher(question).results().count() > 1
                || DATE.matcher(question).results().count() + (question.contains("today") ? 1 : 0)
                   + (question.contains("yesterday") ? 1 : 0) > 1) throw new IllegalArgumentException();
        boolean absolute = date.find();
        boolean yesterday = question.contains("yesterday");
        boolean day = absolute || yesterday || question.contains("today");
        if (last.find()) {
            if (day || range.find()) throw new IllegalArgumentException();
            int n = last.group(1).matches("[0-9]+") ? Integer.parseInt(last.group(1)) : 1;
            String unit = last.group(2);
            long minutes = n * (unit.startsWith("hour") ? 60 : unit.startsWith("day") ? 1440 : 1);
            if (minutes < 1 || minutes > 10080) throw new IllegalArgumentException();
            return new TimeWindow(now.minusMinutes(minutes).toInstant(), now.toInstant(), clock.getZone());
        }
        try {
            LocalDate base = absolute ? LocalDate.parse(date.group()) : now.toLocalDate().minusDays(yesterday ? 1 : 0);
            if (range.find()) {
                var from = base.atTime(time(range, 1)).atZone(clock.getZone());
                var to = base.atTime(time(range, 4)).atZone(clock.getZone());
                if (to.equals(from)) throw new IllegalArgumentException();
                if (to.isBefore(from)) to = to.plusDays(1);
                return new TimeWindow(from.toInstant(), to.toInstant(), clock.getZone());
            }
            if (question.matches(".*\\b(last|past|between|since|until|before|after|week|month|ago|morning|tonight|at|from|hours?|minutes?)\\b.*"))
                throw new IllegalArgumentException();
            if (day) return new TimeWindow(base.atStartOfDay(clock.getZone()).toInstant(),
                base.plusDays(1).atStartOfDay(clock.getZone()).toInstant(), clock.getZone());
            return new TimeWindow(now.minusHours(1).toInstant(), now.toInstant(), clock.getZone());
        } catch (DateTimeException invalid) {
            throw new IllegalArgumentException("Invalid time range");
        }
    }

    private static LocalTime time(java.util.regex.Matcher m, int i) {
        int hour = Integer.parseInt(m.group(i));
        String suffix = m.group(i + 2);
        if (suffix != null) {
            if (hour < 1 || hour > 12) throw new IllegalArgumentException();
            hour = hour % 12 + ("pm".equals(suffix) ? 12 : 0);
        }
        return LocalTime.of(hour, m.group(i+1) == null ? 0 : Integer.parseInt(m.group(i+1)));
    }

    public String label() {
        var format = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(zone);
        return format.format(start) + " to " + format.format(end) + " " + zone;
    }
}
