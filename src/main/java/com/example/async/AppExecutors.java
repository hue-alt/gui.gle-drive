package com.example.async;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class AppExecutors {
    private final ExecutorService executorService = Executors.newVirtualThreadPerTaskExecutor();

    public ExecutorService getExecutorService() {
        return executorService;
    }
    public void shutdown() {
        executorService.shutdown();
    }
}
