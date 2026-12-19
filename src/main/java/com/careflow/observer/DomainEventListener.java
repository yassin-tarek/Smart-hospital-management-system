package com.careflow.observer;

import com.careflow.model.enums.EventType;

/** Observer contract implemented by controllers or listeners reacting to data changes. */
@FunctionalInterface
public interface DomainEventListener {
    void onEvent(EventType type);
}
