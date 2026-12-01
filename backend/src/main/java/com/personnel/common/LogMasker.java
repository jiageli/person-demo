package com.personnel.common;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 日志脱敏：邮箱保留首字符与域名，手机号保留前 3 位与后 4 位。
 * 仅用于日志输出，不改变接口返回、审计明细或数据库中的业务数据。
 */
public final class LogMasker {

    private static final Pattern EMAIL = Pattern.compile(
            "(?i)([a-z0-9._%+-])[a-z0-9._%+-]*@([a-z0-9.-]+\\.[a-z]{2,})");
    private static final Pattern PHONE = Pattern.compile(
            "(?<!\\d)(\\d{3})\\d{3,12}(\\d{4})(?!\\d)");

    private LogMasker() {
    }

    public static String mask(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        String masked = maskEmails(text);
        return maskPhones(masked);
    }

    public static String maskEmails(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        Matcher matcher = EMAIL.matcher(text);
        StringBuffer buffer = new StringBuffer();
        while (matcher.find()) {
            matcher.appendReplacement(buffer, Matcher.quoteReplacement(
                    matcher.group(1) + "***@" + matcher.group(2)));
        }
        matcher.appendTail(buffer);
        return buffer.toString();
    }

    public static String maskPhones(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        Matcher matcher = PHONE.matcher(text);
        StringBuffer buffer = new StringBuffer();
        while (matcher.find()) {
            matcher.appendReplacement(buffer, Matcher.quoteReplacement(
                    matcher.group(1) + "****" + matcher.group(2)));
        }
        matcher.appendTail(buffer);
        return buffer.toString();
    }
}
