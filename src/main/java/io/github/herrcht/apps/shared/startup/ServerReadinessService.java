package io.github.herrcht.apps.shared.startup;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.concurrent.atomic.AtomicBoolean;

@Slf4j
@Service
public class ServerReadinessService {

    private final AtomicBoolean ready = new AtomicBoolean(false);

    public boolean isReady() {
        return ready.get();
    }

    public void markReady() {
        if (ready.compareAndSet(false, true)) {
            log.info("Server readiness state changed: ready=true (API unlocked for traffic)");
        }
    }

    public void markStarting() {
        if (ready.compareAndSet(true, false)) {
            log.info("Server readiness state changed: ready=false (API locked during initialization)");
        }
    }
}