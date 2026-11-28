package com.herubey.fulfillment.stream;

import com.herubey.fulfillment.events.DomainEvents.LiveStreamEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.CopyOnWriteArrayList;

@Slf4j
@Service
public class EventStreamService {

    private static final int MAX_RECENT_EVENTS = 60;
    private final List<SseEmitter> emitters = new CopyOnWriteArrayList<>();
    private final Deque<LiveStreamEvent> recentEvents = new ConcurrentLinkedDeque<>();

    public SseEmitter subscribe() {
        SseEmitter emitter = new SseEmitter(0L);
        emitters.add(emitter);
        emitter.onCompletion(() -> emitters.remove(emitter));
        emitter.onTimeout(() -> emitters.remove(emitter));
        emitter.onError(e -> emitters.remove(emitter));
        try {
            emitter.send(SseEmitter.event().name("connected").data("stream-ready"));
        } catch (IOException e) {
            emitters.remove(emitter);
        }
        return emitter;
    }

    public void broadcast(LiveStreamEvent event) {
        recentEvents.addFirst(event);
        while (recentEvents.size() > MAX_RECENT_EVENTS) {
            recentEvents.removeLast();
        }
        for (SseEmitter emitter : emitters) {
            try {
                emitter.send(SseEmitter.event().name("kafka-event").data(event));
            } catch (Exception ex) {
                emitters.remove(emitter);
            }
        }
    }

    public List<LiveStreamEvent> getRecentEvents() {
        return new ArrayList<>(recentEvents);
    }
}
