package com.example.async;

import com.example.cli.ConsoleSyncDisplay;
import com.example.core.SyncChanges;
import com.example.core.exception.DriveSyncException;
import com.example.model.AccountId;
import com.example.model.ByteSize;
import com.example.model.CloudFile;
import com.example.model.DriveItem;
import com.example.model.ItemId;
import com.example.model.MimeType;
import com.example.repository.InMemoryDriveRepository;
import org.junit.jupiter.api.Test;

import java.io.OutputStream;
import java.io.PrintStream;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AsyncConcurrencyTest {
    private static final MimeType TEXT_MIME = new MimeType("text/plain");

    @Test
    void runsOneThousandConcurrentUpdatesWithoutLosingAny() {
        InMemoryDriveRepository repository = new InMemoryDriveRepository();
        ConsoleSyncDisplay display = new ConsoleSyncDisplay();
        repository.addListener(display);
        AccountId account = new AccountId("user@gmail.com");
        Instant now = Instant.now();

        List<Runnable> tasks = new ArrayList<>();
        for (int i = 0; i < 1000; i++) {
            int index = i;
            DriveItem file = new CloudFile(new ItemId("f-" + index), account, "plik-" + index + ".txt", TEXT_MIME, ItemId.root(), now, false, false, ByteSize.ofBytes(index), "md5-" + index);
            tasks.add(() -> repository.driveSync(account, new SyncChanges(List.of(file), List.of())));
        }

        SyncEngine engine = new SyncEngine(tasks);
        PrintStream originalOut = System.out;
        try {
            System.setOut(new PrintStream(OutputStream.nullOutputStream()));
            engine.runAsyncTasksVirtualThreads();
            engine.checkTasksComplete();
        } finally {
            System.setOut(originalOut);
        }

        assertEquals(1000L, display.getNumOfChanges());
        assertEquals(1000, repository.listContent(account, ItemId.root()).size());
    }

    @Test
    void runsTasksSequentiallyAndInFixedThreadPool() {
        AtomicInteger counter = new AtomicInteger(0);
        List<Runnable> tasks = new ArrayList<>();
        for (int i = 0; i < 50; i++) {
            tasks.add(counter::incrementAndGet);
        }

        SyncEngine engine = new SyncEngine(tasks);
        engine.runSyncTasks();
        assertEquals(50, counter.get());

        engine.runAsyncTasks(4);
        engine.checkTasksComplete();
        assertEquals(100, counter.get());
    }

    @Test
    void rejectsStaleGenerationInRequestCoordinator() throws InterruptedException, ExecutionException {
        RequestCoordinator coordinator = new RequestCoordinator();
        AppExecutors executors = new AppExecutors();
        List<String> acceptedResults = Collections.synchronizedList(new ArrayList<>());

        try {
            long genA = coordinator.increment();
            Future<?> taskA = executors.getExecutorService().submit(() -> {
                sleepSilently(250);
                if (coordinator.isLatestRequest(genA)) {
                    acceptedResults.add("A");
                }
            });

            Thread.sleep(20);
            long genB = coordinator.increment();
            Future<?> taskB = executors.getExecutorService().submit(() -> {
                sleepSilently(30);
                if (coordinator.isLatestRequest(genB)) {
                    acceptedResults.add("B");
                }
            });

            taskB.get();
            taskA.get();
        } finally {
            executors.shutdown();
        }

        assertEquals(2L, coordinator.getCounter());
        assertEquals(List.of("B"), acceptedResults);
    }

    @Test
    void wrapsTaskFailureInDriveSyncException() {
        Runnable failingTask = () -> {
            throw new IllegalStateException("boom");
        };
        SyncEngine engine = new SyncEngine(List.of(failingTask));
        engine.runAsyncTasksVirtualThreads();

        DriveSyncException ex = assertThrows(DriveSyncException.class, engine::checkTasksComplete);
        assertInstanceOf(IllegalStateException.class, ex.getCause());
        assertEquals("boom", ex.getCause().getMessage());
    }

    private static void sleepSilently(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
