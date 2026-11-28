package com.herubey.fulfillment.stream;

import com.herubey.fulfillment.events.DomainEvents.LiveStreamEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;

@RestController
@RequestMapping("/api/stream")
@RequiredArgsConstructor
public class StreamController {

    private final EventStreamService eventStreamService;

    @GetMapping(value = "/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamEvents() {
        return eventStreamService.subscribe();
    }

    @GetMapping("/recent")
    public List<LiveStreamEvent> recentEvents() {
        return eventStreamService.getRecentEvents();
    }
}
