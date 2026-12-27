package com.example.async;

import com.example.core.exception.DriveSyncException;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public class SyncEngine{
    private final List<Runnable> tasks;
    private final List<Future<?>> sentTasks = new ArrayList<>();

    public SyncEngine(List<Runnable> tasks) {
        this.tasks = List.copyOf(tasks);
    }

    public void runSyncTasks(){
        for(Runnable task : tasks){
            task.run();
        }
    }
    public void runAsyncTasks(int threadCount){
        ExecutorService executorService = Executors.newFixedThreadPool(threadCount);
        for(Runnable task : tasks){
            Future<?> future = executorService.submit(task);
            sentTasks.add(future);
        }
        executorService.shutdown();
    }

    public void runAsyncTasksVirtualThreads(){
        ExecutorService executorService = Executors.newVirtualThreadPerTaskExecutor();
        for(Runnable task : tasks){
            Future<?> future = executorService.submit(task);
            sentTasks.add(future);
        }
        executorService.shutdown();
    }

    public void checkTasksComplete() {
        try {
            for (Future<?> future : sentTasks) {
                try {
                    future.get();
                } catch (ExecutionException e) {
                    throw new DriveSyncException("Task execution failed", e.getCause());
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new DriveSyncException("Waiting for tasks interrupted", e);
                }
            }
        } finally {
            sentTasks.clear();
        }
    }
}
