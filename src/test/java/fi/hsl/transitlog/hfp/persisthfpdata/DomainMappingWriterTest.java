package fi.hsl.transitlog.hfp.persisthfpdata;

import org.junit.jupiter.api.Test;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DomainMappingWriterTest {
    private static final Duration MAX_PAST = Duration.ofDays(30);
    private static final Duration MAX_FUTURE = Duration.ofDays(5);
    private static final Instant NOW = Instant.parse("2026-09-30T12:00:00Z");

    @Test
    void rejectsTimestampMoreThanFiveDaysAheadOfNow() {
        Timestamp receivedAt = Timestamp.from(NOW.plus(Duration.ofDays(3)));
        Timestamp tst = Timestamp.from(receivedAt.toInstant().plus(Duration.ofDays(4)));

        assertFalse(DomainMappingWriter.isTimestampWithinRange(tst, receivedAt, MAX_PAST, MAX_FUTURE, NOW));
    }

    @Test
    void acceptsTimestampWithinFiveDaysOfNowAndReceivedAt() {
        Timestamp receivedAt = Timestamp.from(NOW.plus(Duration.ofDays(3)));
        Timestamp tst = Timestamp.from(NOW.plus(Duration.ofDays(4)));

        assertTrue(DomainMappingWriter.isTimestampWithinRange(tst, receivedAt, MAX_PAST, MAX_FUTURE, NOW));
    }

    @Test
    void rejectsMissingReceivedAt() {
        Timestamp tst = Timestamp.from(NOW);

        assertFalse(DomainMappingWriter.isTimestampWithinRange(tst, null, MAX_PAST, MAX_FUTURE, NOW));
    }
}