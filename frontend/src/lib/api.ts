import {
  AuthUser,
  DashboardMetrics,
  DeadLetterEvent,
  LiveStreamEvent,
  Order,
  OrderDetailResponse,
  OrderStatus,
  Product,
} from "./types";

export const API_BASE =
  process.env.NEXT_PUBLIC_API_URL || "http://localhost:8080";

const TOKEN_KEY = "fulfillment_jwt";
const USER_KEY = "fulfillment_user";

export function getStoredToken(): string | null {
  if (typeof window === "undefined") return null;
  return localStorage.getItem(TOKEN_KEY);
}

export function getStoredUser(): AuthUser | null {
  if (typeof window === "undefined") return null;
  const raw = localStorage.getItem(USER_KEY);
  if (!raw) return null;
  try {
    return JSON.parse(raw) as AuthUser;
  } catch {
    return null;
  }
}

export function saveAuth(auth: AuthUser): void {
  if (auth.token) {
    localStorage.setItem(TOKEN_KEY, auth.token);
  }
  localStorage.setItem(USER_KEY, JSON.stringify(auth));
}

export function clearAuth(): void {
  localStorage.removeItem(TOKEN_KEY);
  localStorage.removeItem(USER_KEY);
}

async function request<T>(path: string, options: RequestInit = {}): Promise<T> {
  const token = getStoredToken();
  const headers: Record<string, string> = {
    "Content-Type": "application/json",
    ...(options.headers as Record<string, string> | undefined),
  };
  if (token) {
    headers["Authorization"] = `Bearer ${token}`;
  }

  const res = await fetch(`${API_BASE}${path}`, {
    ...options,
    headers,
    cache: "no-store",
  });

  if (res.status === 401 || res.status === 403) {
    if (typeof window !== "undefined" && !path.startsWith("/api/auth")) {
      clearAuth();
      window.location.href = "/login";
    }
    throw new Error("Unauthorized");
  }

  if (!res.ok) {
    const body = await res.json().catch(() => ({}));
    throw new Error(body.message || `Request failed (${res.status})`);
  }

  return res.json() as Promise<T>;
}

export const api = {
  login: (email: string, password: string) =>
    request<AuthUser>("/api/auth/login", {
      method: "POST",
      body: JSON.stringify({ email, password }),
    }),

  demoLogin: () =>
    request<AuthUser>("/api/auth/demo-login", {
      method: "POST",
    }),

  getMetrics: () => request<DashboardMetrics>("/api/dashboard/metrics"),

  listOrders: (status?: OrderStatus, limit = 50) => {
    const params = new URLSearchParams({ limit: String(limit) });
    if (status) params.set("status", status);
    return request<Order[]>(`/api/orders?${params.toString()}`);
  },

  getOrderDetail: (orderId: string) =>
    request<OrderDetailResponse>(`/api/orders/${orderId}`),

  createOrder: (
    payload: {
      customerName: string;
      customerEmail: string;
      shippingCity: string;
      items: { productId: string; quantity: number }[];
    },
    idempotencyKey?: string
  ) =>
    request<Order>("/api/orders", {
      method: "POST",
      headers: idempotencyKey ? { "Idempotency-Key": idempotencyKey } : {},
      body: JSON.stringify(payload),
    }),

  listInventory: () => request<Product[]>("/api/inventory"),

  restockProduct: (productId: string, quantity: number) =>
    request<Product>(`/api/inventory/${productId}/restock`, {
      method: "POST",
      body: JSON.stringify({ quantity }),
    }),

  listDlt: () => request<DeadLetterEvent[]>("/api/dlt"),

  replayDlt: (id: string) =>
    request<DeadLetterEvent>(`/api/dlt/${id}/replay`, { method: "POST" }),

  discardDlt: (id: string) =>
    request<DeadLetterEvent>(`/api/dlt/${id}/discard`, { method: "POST" }),

  fireBurst: (count = 15) =>
    request<{ createdCount: number; orderIds: string[] }>(
      `/api/simulator/burst?count=${count}`,
      { method: "POST" }
    ),

  toggleFault: (enabled: boolean) =>
    request<{ carrierOutageEnabled: boolean }>("/api/simulator/fault", {
      method: "POST",
      body: JSON.stringify({ enabled }),
    }),

  getRecentEvents: () => request<LiveStreamEvent[]>("/api/stream/recent"),
};

export function createEventStreamUrl(): string | null {
  const token = getStoredToken();
  if (!token) return null;
  return `${API_BASE}/api/stream/events?token=${encodeURIComponent(token)}`;
}
