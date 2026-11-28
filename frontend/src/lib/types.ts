export type OrderStatus =
  | "PENDING"
  | "INVENTORY_RESERVED"
  | "SHIPPED"
  | "COMPLETED"
  | "CANCELLED";

export interface AuthUser {
  token: string | null;
  email: string;
  fullName: string;
  role: string;
}

export interface Product {
  id: string;
  sku: string;
  name: string;
  category: string;
  warehouseCode: string;
  availableQty: number;
  reservedQty: number;
  unitPrice: number;
  version: number;
  updatedAt: string;
}

export interface OrderItem {
  id: string;
  productId: string;
  sku: string;
  productName: string;
  quantity: number;
  unitPrice: number;
}

export interface Order {
  id: string;
  idempotencyKey?: string;
  customerName: string;
  customerEmail: string;
  shippingCity: string;
  status: OrderStatus;
  totalAmount: number;
  failureReason?: string;
  createdAt: string;
  updatedAt: string;
  items: OrderItem[];
}

export interface OrderTimelineEntry {
  id: string;
  orderId: string;
  eventType: string;
  stage: string;
  message: string;
  occurredAt: string;
}

export interface Shipment {
  id: string;
  orderId: string;
  trackingNumber: string;
  carrier: string;
  warehouseCode: string;
  status: string;
  dispatchedAt: string;
}

export interface OrderDetailResponse {
  order: Order;
  timeline: OrderTimelineEntry[];
  shipment: Shipment | null;
}

export interface DeadLetterEvent {
  id: string;
  originalTopic: string;
  dltTopic: string;
  eventKey: string | null;
  payload: string;
  errorMessage: string;
  status: "PENDING" | "REPLAYED" | "DISCARDED";
  createdAt: string;
  replayedAt: string | null;
}

export interface DashboardMetrics {
  totalOrders: number;
  completedOrders: number;
  inProgressOrders: number;
  cancelledOrders: number;
  pendingOutboxEvents: number;
  pendingDltEvents: number;
  totalAvailableUnits: number;
  totalReservedUnits: number;
  carrierOutageEnabled: boolean;
}

export interface LiveStreamEvent {
  id: string;
  topic: string;
  eventType: string;
  aggregateId: string;
  summary: string;
  severity: "INFO" | "SUCCESS" | "WARNING" | "ERROR";
  timestamp: string;
}
