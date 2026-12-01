package com.personnel;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.LoggingEvent;
import com.personnel.common.LogMasker;
import com.personnel.logging.MaskingMessageConverter;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class LogMaskerTest {

    @Test
    void masksEmailAndPhoneButKeepsContext() {
        String raw = "create failed email=zhangwei@example.com phone=13800000001 requestId=abc";
        assertThat(LogMasker.mask(raw))
                .isEqualTo("create failed email=z***@example.com phone=138****0001 requestId=abc");
    }

    @Test
    void handlesNullAndNonPii() {
        assertThat(LogMasker.mask(null)).isNull();
        assertThat(LogMasker.mask("employee E001 status ACTIVE"))
                .isEqualTo("employee E001 status ACTIVE");
    }

    @Test
    void logbackConverterMasksBeforeOutput() {
        LoggerContext context = new LoggerContext();
        Logger logger = context.getLogger("log-masking-test");
        LoggingEvent event = new LoggingEvent("log-masking-test", logger, Level.INFO,
                "email=zhangwei@example.com phone=13800000001", null, null);
        MaskingMessageConverter converter = new MaskingMessageConverter();
        converter.start();
        assertThat(converter.convert(event))
                .isEqualTo("email=z***@example.com phone=138****0001");
    }
}
