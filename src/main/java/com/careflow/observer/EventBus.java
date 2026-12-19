package com.careflow.observer;

import com.careflow.model.enums.EventType;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Thread-safe Observer hub that broadcasts domain changes across services and screens.
 * Listeners must unsubscribe when their screen is closed to avoid leaks.
 */
public class EventBus {

    private final Map<EventType, List<DomainEventListener>> listeners =
            new EnumMap<>(EventType.class);

    public EventBus() {
        for (EventType type : EventType.values()) {
            listeners.put(type, new CopyOnWriteArrayList<>());
        }
    }

    public void subscribe(EventType type, DomainEventListener listener) {
        if (type == null || listener == null) {
            return;
        }
        List<DomainEventListener> list = listeners.get(type);
        if (!list.contains(listener)) {
            list.add(listener);
        }
    }

    public void unsubscribe(EventType type, DomainEventListener listener) {
        if (type == null || listener == null) {
            return;
        }
        listeners.get(type).remove(listener);
    }

    public void unsubscribeAll(DomainEventListener listener) {
        if (listener == null) {
            return;
        }
        for (List<DomainEventListener> list : listeners.values()) {
            list.remove(listener);
        }
    }

    public void publish(EventType type) {
        if (type == null) {
            return;
        }
        for (DomainEventListener listener : listeners.get(type)) {
            listener.onEvent(type);
        }
    }
}
