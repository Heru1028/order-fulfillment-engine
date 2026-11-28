package com.herubey.fulfillment.shipping;

import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicBoolean;

@Component
public class FaultSimulationState {

    private final AtomicBoolean carrierOutageEnabled = new AtomicBoolean(false);

    public boolean isCarrierOutageEnabled() {
        return carrierOutageEnabled.get();
    }

    public boolean setCarrierOutageEnabled(boolean enabled) {
        carrierOutageEnabled.set(enabled);
        return enabled;
    }
}
