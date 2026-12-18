package com.brick.inbox.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

@Service
@Slf4j
public class InboxSseService {

    private final Map<String, List<SseEmitter>> emitters = new ConcurrentHashMap<>();

    public SseEmitter subscribe(UUID orgId, UUID userId) {
        String key = key(orgId, userId);
        SseEmitter emitter = new SseEmitter(0L);
        emitters.compute(key, (k, list) -> {
            List<SseEmitter> target = list != null ? list : new CopyOnWriteArrayList<>();
            target.add(emitter);
            return target;
        });

        emitter.onCompletion(() -> removeEmitter(key, emitter));
        emitter.onTimeout(() -> removeEmitter(key, emitter));
        emitter.onError(ex -> removeEmitter(key, emitter));

        try {
            emitter.send(SseEmitter.event()
                    .name("connected")
                    .data(Map.of("status", "connected", "userId", userId.toString())));
        } catch (IOException ex) {
            removeEmitter(key, emitter);
        }
        return emitter;
    }

    public void notifyUser(UUID orgId, UUID userId, String eventType, Map<String, Object> payload) {
        if (orgId == null || userId == null) {
            return;
        }
        String key = key(orgId, userId);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    deliverNow(key, eventType, payload);
                }
            });
            return;
        }
        deliverNow(key, eventType, payload);
    }

    private void deliverNow(String key, String eventType, Map<String, Object> payload) {
        List<SseEmitter> list = emitters.get(key);
        if (list == null || list.isEmpty()) {
            return;
        }
        for (SseEmitter emitter : list) {
            try {
                emitter.send(SseEmitter.event()
                        .name(eventType != null ? eventType : "inbox-updated")
                        .data(payload != null ? payload : Map.of("type", "refresh")));
            } catch (Exception ex) {
                removeEmitter(key, emitter);
            }
        }
    }

    private void removeEmitter(String key, SseEmitter emitter) {
        emitters.computeIfPresent(key, (k, list) -> {
            list.remove(emitter);
            return list.isEmpty() ? null : list;
        });
    }

    private String key(UUID orgId, UUID userId) {
        return orgId + ":" + userId;
    }
}
