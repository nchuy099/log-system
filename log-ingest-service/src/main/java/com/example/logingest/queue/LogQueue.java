package com.example.logingest.queue;

import com.example.logingest.model.LogEvent;
import java.util.Collection;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;
import org.springframework.stereotype.Component;

@Component
public class LogQueue {

    private final BlockingQueue<LogEvent> delegate;

    public LogQueue(BlockingQueue<LogEvent> delegate) {
        this.delegate = delegate;
    }

    public boolean offer(LogEvent event) {
        return delegate.offer(event);
    }

    public LogEvent poll(long timeout, TimeUnit unit) throws InterruptedException {
        return delegate.poll(timeout, unit);
    }

    public int drainTo(Collection<LogEvent> events, int maxElements) {
        return delegate.drainTo(events, maxElements);
    }

    public int size() {
        return delegate.size();
    }
}
