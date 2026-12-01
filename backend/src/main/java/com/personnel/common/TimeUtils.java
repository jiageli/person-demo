package com.personnel.common;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

public final class TimeUtils {

    public static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final DateTimeFormatter OFFSET_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX");

    private TimeUtils() {
    }

    public static String toIsoOffset(LocalDateTime value) {
        if (value == null) {
            return null;
        }
        OffsetDateTime odt = value.atZone(ZONE).toOffsetDateTime();
        return OFFSET_FORMATTER.format(odt);
    }

    public static LocalDateTime now() {
        return LocalDateTime.now(ZONE);
    }
}
