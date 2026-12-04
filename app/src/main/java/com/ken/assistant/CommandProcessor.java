package com.ken.assistant;

import java.util.Calendar;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class CommandProcessor {
    enum Type {
        CALL,
        TIME,
        DATE,
        OPEN_APP,
        FLASHLIGHT,
        ALARM,
        REMINDER,
        SEND_TEXT,
        SEND_WHATSAPP,
        UNKNOWN
    }

    static final class Command {
        final Type type;
        final String argument;
        final String message;
        final int hour;
        final int minute;
        final long triggerAtMillis;
        final boolean enabled;

        Command(Type type, String argument) {
            this(type, argument, "", -1, -1, 0L, false);
        }

        Command(
                Type type,
                String argument,
                String message,
                int hour,
                int minute,
                long triggerAtMillis,
                boolean enabled) {
            this.type = type;
            this.argument = argument;
            this.message = message;
            this.hour = hour;
            this.minute = minute;
            this.triggerAtMillis = triggerAtMillis;
            this.enabled = enabled;
        }
    }

    private static final Pattern[] CALL_PATTERNS = {
            Pattern.compile(
                    "^(?:(?:can|could|would|will)\\s+you\\s+)?"
                            + "(?:please\\s+)?"
                            + "(?:call|phone|dial|ring)\\s+"
                            + "(?:up\\s+)?(?:me\\s+)?"
                            + "(.+?)"
                            + "(?:\\s+(?:for\\s+me|please|now))?$"),
            Pattern.compile(
                    "^(?:(?:can|could|would|will)\\s+you\\s+)?"
                            + "(?:please\\s+)?get\\s+(?:me\\s+)?"
                            + "(.+?)\\s+(?:on|over)\\s+the\\s+phone"
                            + "(?:\\s+for\\s+me)?$")
    };
    private static final Pattern WHATSAPP_TO_PATTERN = Pattern.compile(
            "^(?:send\\s+)?(?:a\\s+)?whatsapp(?:\\s+message)?\\s+to\\s+(.+?)"
                    + "(?:\\s+(?:say|says|saying|that\\s+says|with\\s+message)\\s+(.+))?$");
    private static final Pattern WHATSAPP_ON_PATTERN = Pattern.compile(
            "^message\\s+(.+?)\\s+on\\s+whatsapp"
                    + "(?:\\s+(?:say|says|saying|that\\s+says|with\\s+message)\\s+(.+))?$");
    private static final Pattern WHATSAPP_COMPOUND_PATTERN = Pattern.compile(
            "^(?:open|launch|start)\\s+whatsapp\\s+(?:and|then)\\s+"
                    + "(?:text|message)\\s+(.+?)"
                    + "(?:\\s+(?:say|says|saying|that\\s+says|with\\s+message)\\s+(.+))?$");
    private static final Pattern TEXT_PATTERN = Pattern.compile(
            "^(?:send\\s+)?(?:a\\s+)?(?:text|sms|text\\s+message|message)\\s+to\\s+(.+?)"
                    + "(?:\\s+(?:say|says|saying|that\\s+says|with\\s+message)\\s+(.+))?$");
    private static final Pattern TEXT_VERB_PATTERN = Pattern.compile(
            "^text\\s+(.+?)\\s+(?:say|says|saying|that\\s+says|with\\s+message)\\s+(.+)$");
    private static final Pattern RELATIVE_REMINDER_PATTERN = Pattern.compile(
            "^remind\\s+me\\s+in\\s+(\\d+)\\s+"
                    + "(minutes?|hours?|days?)\\s+(?:to\\s+|that\\s+)?(.+)$");
    private static final Pattern CLOCK_REMINDER_PATTERN = Pattern.compile(
            "^remind\\s+me\\s+(?:at|for)\\s+(\\d{1,2})"
                    + "(?:\\s+(\\d{2}))?\\s*(am|pm|a\\s+m|p\\s+m)?"
                    + "\\s+(?:to\\s+|that\\s+)(.+)$");
    private static final Pattern ALARM_PATTERN = Pattern.compile(
            "^(?:set|create)\\s+(?:me\\s+)?(?:(?:an?|the)\\s+)?alarm"
                    + "\\s+(?:(?:for|at|to)\\s+)?(\\d{1,2})"
                    + "(?:\\s+(\\d{2}))?\\s*(am|pm|a\\s+m|p\\s+m)?"
                    + "(?:\\s+o\\s+clock)?"
                    + "(?:\\s+(in\\s+the\\s+morning|in\\s+the\\s+evening|at\\s+night))?"
                    + "(?:\\s+(?:called|named|labelled)\\s+(.+))?$");
    private static final Pattern OPEN_APP_PATTERN = Pattern.compile(
            "^(?:open|launch|start)\\s+(?:the\\s+)?(.+?)(?:\\s+app)?$");

    private CommandProcessor() {
    }

    static Command parse(String spokenText) {
        String text = normalize(spokenText);

        if (text.startsWith("hey ken ")) {
            text = text.substring(8).trim();
        } else if (text.equals("hey ken")) {
            return new Command(Type.UNKNOWN, "");
        } else if (text.startsWith("ken ")) {
            text = text.substring(4).trim();
        }

        for (Pattern callPattern : CALL_PATTERNS) {
            Matcher callMatcher = callPattern.matcher(text);
            if (callMatcher.matches()) {
                String person = callMatcher.group(1).trim();
                if (!person.isEmpty()) {
                    return new Command(Type.CALL, person);
                }
            }
        }

        if (text.contains("flashlight") || text.contains("torch")) {
            boolean enabled = !(text.contains("off")
                    || text.contains("disable")
                    || text.contains("stop"));
            return new Command(
                    Type.FLASHLIGHT,
                    "",
                    "",
                    -1,
                    -1,
                    0L,
                    enabled);
        }

        Matcher whatsappMatcher = WHATSAPP_COMPOUND_PATTERN.matcher(text);
        if (!whatsappMatcher.matches()) {
            whatsappMatcher = WHATSAPP_TO_PATTERN.matcher(text);
        }
        if (!whatsappMatcher.matches()) {
            whatsappMatcher = WHATSAPP_ON_PATTERN.matcher(text);
        }
        if (whatsappMatcher.matches()) {
            return messageCommand(
                    Type.SEND_WHATSAPP,
                    whatsappMatcher.group(1),
                    whatsappMatcher.group(2));
        }

        Matcher textMatcher = TEXT_PATTERN.matcher(text);
        if (!textMatcher.matches()) {
            textMatcher = TEXT_VERB_PATTERN.matcher(text);
        }
        if (textMatcher.matches()) {
            return messageCommand(
                    Type.SEND_TEXT,
                    textMatcher.group(1),
                    textMatcher.group(2));
        }

        Matcher relativeReminder = RELATIVE_REMINDER_PATTERN.matcher(text);
        if (relativeReminder.matches()) {
            long amount = Long.parseLong(relativeReminder.group(1));
            String unit = relativeReminder.group(2);
            long unitMillis = unit.startsWith("day")
                    ? 24L * 60L * 60L * 1000L
                    : unit.startsWith("hour")
                            ? 60L * 60L * 1000L
                            : 60L * 1000L;
            long delay = Math.min(amount * unitMillis, 365L * 24L * 60L * 60L * 1000L);
            return new Command(
                    Type.REMINDER,
                    relativeReminder.group(3).trim(),
                    "",
                    -1,
                    -1,
                    System.currentTimeMillis() + delay,
                    false);
        }

        Matcher clockReminder = CLOCK_REMINDER_PATTERN.matcher(text);
        if (clockReminder.matches()) {
            ParsedTime parsed = parseTime(
                    clockReminder.group(1),
                    clockReminder.group(2),
                    clockReminder.group(3));
            if (parsed != null) {
                return new Command(
                        Type.REMINDER,
                        clockReminder.group(4).trim(),
                        "",
                        parsed.hour,
                        parsed.minute,
                        nextOccurrence(parsed.hour, parsed.minute),
                        false);
            }
        }

        Matcher alarmMatcher = ALARM_PATTERN.matcher(text);
        if (alarmMatcher.matches()) {
            ParsedTime parsed = parseTime(
                    alarmMatcher.group(1),
                    alarmMatcher.group(2),
                    alarmMarker(alarmMatcher.group(3), alarmMatcher.group(4)));
            if (parsed != null) {
                String label = alarmMatcher.group(5);
                return new Command(
                        Type.ALARM,
                        label == null ? "Ken alarm" : label.trim(),
                        "",
                        parsed.hour,
                        parsed.minute,
                        0L,
                        false);
            }
        }

        Matcher openMatcher = OPEN_APP_PATTERN.matcher(text);
        if (openMatcher.matches()) {
            return new Command(Type.OPEN_APP, openMatcher.group(1).trim());
        }

        if (text.contains("time") || text.equals("what is the hour")) {
            return new Command(Type.TIME, "");
        }

        if (text.contains("date")
                || text.equals("what day is it")
                || text.equals("what day is today")
                || text.equals("tell me the day")
                || text.equals("what is today")
                || text.equals("which day is it")) {
            return new Command(Type.DATE, "");
        }

        return new Command(Type.UNKNOWN, "");
    }

    private static Command messageCommand(Type type, String recipient, String message) {
        return new Command(
                type,
                recipient.trim(),
                message == null ? "" : message.trim(),
                -1,
                -1,
                0L,
                false);
    }

    private static ParsedTime parseTime(String hourText, String minuteText, String markerText) {
        int hour = Integer.parseInt(hourText);
        int minute = minuteText == null ? 0 : Integer.parseInt(minuteText);
        if (minute < 0 || minute > 59) {
            return null;
        }

        String marker = markerText == null
                ? ""
                : markerText.replace(" ", "");
        if (!marker.isEmpty()) {
            if (hour < 1 || hour > 12) {
                return null;
            }
            if (marker.equals("pm") && hour != 12) {
                hour += 12;
            } else if (marker.equals("am") && hour == 12) {
                hour = 0;
            }
        } else if (hour < 0 || hour > 23) {
            return null;
        }
        return new ParsedTime(hour, minute);
    }

    private static String alarmMarker(String shortMarker, String wordMarker) {
        if (shortMarker != null && !shortMarker.trim().isEmpty()) {
            return shortMarker;
        }
        if (wordMarker == null) {
            return null;
        }
        return wordMarker.contains("morning") ? "am" : "pm";
    }

    private static long nextOccurrence(int hour, int minute) {
        Calendar calendar = Calendar.getInstance();
        long now = calendar.getTimeInMillis();
        calendar.set(Calendar.HOUR_OF_DAY, hour);
        calendar.set(Calendar.MINUTE, minute);
        calendar.set(Calendar.SECOND, 0);
        calendar.set(Calendar.MILLISECOND, 0);
        if (calendar.getTimeInMillis() <= now) {
            calendar.add(Calendar.DAY_OF_YEAR, 1);
        }
        return calendar.getTimeInMillis();
    }

    private static final class ParsedTime {
        final int hour;
        final int minute;

        ParsedTime(int hour, int minute) {
            this.hour = hour;
            this.minute = minute;
        }
    }

    static String normalize(String value) {
        if (value == null) {
            return "";
        }
        return value.toLowerCase(Locale.ROOT)
                .replaceAll("[\\p{Punct}]", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }
}
