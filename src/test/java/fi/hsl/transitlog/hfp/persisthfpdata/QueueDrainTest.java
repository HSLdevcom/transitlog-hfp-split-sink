package fi.hsl.transitlog.hfp.persisthfpdata;

import fi.hsl.common.hfp.proto.Hfp;
import fi.hsl.common.pulsar.PulsarApplication;
import fi.hsl.transitlog.hfp.domain.EventFactory;
import fi.hsl.transitlog.hfp.domain.VehiclePosition;
import fi.hsl.transitlog.hfp.domain.repositories.EventRepository;
import fi.hsl.transitlog.hfp.persisthfpdata.archivetodw.DWUpload;
import org.apache.pulsar.client.api.MessageId;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadInfo;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class QueueDrainTest {
    @Test
    void messageArrivingDuringDrainIsSavedInNextBatch() throws Exception {
        PulsarApplication pulsar = mock(PulsarApplication.class, RETURNS_DEEP_STUBS);
        EventFactory factory = mock(EventFactory.class);
        VehiclePosition event = mock(VehiclePosition.class);
        Timestamp now = Timestamp.from(Instant.now());
        when(event.getTst()).thenReturn(now);
        when(event.getReceived_at()).thenReturn(now);
        when(factory.createVehiclePositionEvent(any(), any())).thenReturn(event);

        DumpService dump = new DumpService();
        EventRepository repository = mock(EventRepository.class);
        ReflectionTestUtils.setField(dump, "eventRepository", repository);
        DomainMappingWriter writer = new DomainMappingWriter(mock(DWUpload.class), pulsar, dump, factory, 30, 5);
        MessageId messageId = mock(MessageId.class);
        Hfp.Data data = Hfp.Data.newBuilder().setTopic(Hfp.Topic.newBuilder().setEventType(Hfp.Topic.EventType.VP)
                .setJourneyType(Hfp.Topic.JourneyType.journey).buildPartial()).buildPartial();

        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            Future<?> processing;
            synchronized (writer.eventQueue) {
                CountDownLatch started = new CountDownLatch(1);
                AtomicReference<Thread> worker = new AtomicReference<>();
                processing = executor.submit(() -> {
                    worker.set(Thread.currentThread());
                    started.countDown();
                    writer.process(messageId, data);
                    return null;
                });
                assertTrue(started.await(5, TimeUnit.SECONDS));
                await().atMost(Duration.ofSeconds(5)).until(() -> {
                    ThreadInfo info = ManagementFactory.getThreadMXBean().getThreadInfo(worker.get().threadId());
                    return processing.isDone() || (info != null && info.getLockInfo() != null
                            && info.getLockInfo().getIdentityHashCode() == System.identityHashCode(writer.eventQueue));
                });
                assertFalse(processing.isDone());
                assertTrue(dump.dump(writer.eventQueue).isEmpty());
            }
            processing.get(5, TimeUnit.SECONDS);
            assertEquals(Collections.singletonList(messageId), dump.dump(writer.eventQueue));
            verify(repository).saveAll(Collections.singletonList(event));
        } finally {
            executor.shutdownNow();
        }
    }
}
