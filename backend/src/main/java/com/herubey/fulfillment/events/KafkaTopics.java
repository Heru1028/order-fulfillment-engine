package com.herubey.fulfillment.events;

public final class KafkaTopics {
    public static final String ORDERS_CREATED = "orders.created";
    public static final String INVENTORY_EVENTS = "inventory.events";
    public static final String SHIPPING_EVENTS = "shipping.events";

    public static final String ORDERS_CREATED_DLT = "orders.created.dlt";
    public static final String INVENTORY_EVENTS_DLT = "inventory.events.dlt";
    public static final String SHIPPING_EVENTS_DLT = "shipping.events.dlt";

    private KafkaTopics() {}
}
