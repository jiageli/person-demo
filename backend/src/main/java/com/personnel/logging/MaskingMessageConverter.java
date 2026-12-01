package com.personnel.logging;

import ch.qos.logback.classic.pattern.MessageConverter;
import ch.qos.logback.classic.spi.ILoggingEvent;
import com.personnel.common.LogMasker;

/**
 * Logback 消息转换器：所有日志消息在输出前统一脱敏邮箱与手机号。
 */
public class MaskingMessageConverter extends MessageConverter {

    @Override
    public String convert(ILoggingEvent event) {
        return LogMasker.mask(super.convert(event));
    }
}
