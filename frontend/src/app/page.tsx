"use client";

import { useCallback, useEffect, useState } from "react";
import Link from "next/link";
import {
  AlertTriangle,
  Boxes,
  CheckCircle2,
  Flame,
  Plus,
  RefreshCw,
  ShieldAlert,
  Terminal,
  Zap,
} from "lucide-react";
import { AppShell } from "@/components/AppShell";
import { CreateOrderModal } from "@/components/CreateOrderModal";
import { OrderDetailDrawer } from "@/components/OrderDetailDrawer";
import { OrderStatusBadge } from "@/components/StatusBadge";
import { api, createEventStreamUrl } from "@/lib/api";
import {
  DashboardMetrics,
  LiveStreamEvent,
  Order,
  Product,
} from "@/lib/types";

export default function ControlTowerPage() {
  const [metrics, setMetrics] = useState<DashboardMetrics | null>(null);
  const [orders, setOrders] = useState<Order[]>([]);
  const [products, setProducts] = useState<Product[]>([]);
  const [events, setEvents] = useState<LiveStreamEvent[]>([]);
  const [sseConnected, setSseConnected] = useState(false);
  const [modalOpen, setModalOpen] = useState(false);
  const [selectedOrderId, setSelectedOrderId] = useState<string | null>(null);
  const [bursting, setBursting] = useState(false);
  const [togglingFault, setTogglingFault] = useState(false);

  const loadSnapshot = useCallback(async () => {
    try {
      const [m, o, p, recent] = await Promise.all([
        api.getMetrics(),
        api.listOrders(undefined, 15),
        api.listInventory(),
        api.getRecentEvents(),
      ]);
      setMetrics(m);
      setOrders(o);
      setProducts(p);
      setEvents((prev) => (prev.length > recent.length ? prev : recent));
    } catch {
      // Auth redirect handled in api client
    }
  }, []);

  useEffect(() => {
    loadSnapshot();
    const interval = setInterval(loadSnapshot, 4000);
    return () => clearInterval(interval);
  }, [loadSnapshot]);

  useEffect(() => {
    const url = createEventStreamUrl();
    if (!url) return;

    const es = new EventSource(url);
    es.addEventListener("connected", () => setSseConnected(true));
    es.addEventListener("kafka-event", (msg) => {
      try {
        const parsed = JSON.parse((msg as MessageEvent).data) as LiveStreamEvent;
        setEvents((prev) => [parsed, ...prev].slice(0, 50));
        loadSnapshot();
      } catch {
        // Ignore malformed event
      }
    });
    es.onerror = () => setSseConnected(false);

    return () => {
      es.close();
      setSseConnected(false);
    };
  }, [loadSnapshot]);

  const handleBurst = async () => {
    setBursting(true);
    try {
      await api.fireBurst(15);
      await loadSnapshot();
    } finally {
      setBursting(false);
    }
  };

  const handleToggleFault = async () => {
    if (!metrics) return;
    setTogglingFault(true);
    try {
      const res = await api.toggleFault(!metrics.carrierOutageEnabled);
      setMetrics({ ...metrics, carrierOutageEnabled: res.carrierOutageEnabled });
    } finally {
      setTogglingFault(false);
    }
  };

  const severityColor = (sev: LiveStreamEvent["severity"]) => {
    switch (sev) {
      case "SUCCESS":
        return "text-emerald-400 border-emerald-500/30 bg-emerald-500/10";
      case "WARNING":
        return "text-amber-400 border-amber-500/30 bg-amber-500/10";
      case "ERROR":
        return "text-rose-400 border-rose-500/30 bg-rose-500/10";
      default:
        return "text-cyan-400 border-cyan-500/30 bg-cyan-500/10";
    }
  };

  return (
    <AppShell
      sseConnected={sseConnected}
      pendingDlt={metrics?.pendingDltEvents ?? 0}
    >
      {/* Top Action Bar */}
      <div className="flex flex-col lg:flex-row lg:items-center justify-between gap-4 mb-6">
        <div>
          <h1 className="text-2xl font-bold text-white tracking-tight">
            Operations Control Tower
          </h1>
          <p className="text-sm text-slate-400 mt-0.5">
            Real-time Apache Kafka order saga pipeline, Transactional Outbox, and
            DLT replay
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2.5">
          <button
            onClick={() => setModalOpen(true)}
            className="inline-flex items-center gap-2 px-4 py-2 rounded-xl bg-indigo-600 hover:bg-indigo-500 text-white text-sm font-medium shadow-lg shadow-indigo-500/20 transition"
          >
            <Plus className="h-4 w-4" />
            <span>New Order</span>
          </button>

          <button
            onClick={handleBurst}
            disabled={bursting}
            className="inline-flex items-center gap-2 px-4 py-2 rounded-xl bg-cyan-600/20 hover:bg-cyan-600/30 text-cyan-300 border border-cyan-500/40 text-sm font-medium transition disabled:opacity-50"
          >
            <Zap className="h-4 w-4" />
            <span>{bursting ? "Firing..." : "Fire 15 Concurrent Orders"}</span>
          </button>

          <button
            onClick={handleToggleFault}
            disabled={togglingFault || !metrics}
            className={`inline-flex items-center gap-2 px-4 py-2 rounded-xl text-sm font-medium border transition ${
              metrics?.carrierOutageEnabled
                ? "bg-rose-600/25 text-rose-200 border-rose-500/60 shadow-lg shadow-rose-500/10"
                : "bg-slate-800/80 hover:bg-slate-800 text-slate-300 border-slate-700"
            }`}
          >
            <Flame className="h-4 w-4" />
            <span>
              Carrier Outage: {metrics?.carrierOutageEnabled ? "ON" : "OFF"}
            </span>
          </button>
        </div>
      </div>

      {metrics?.carrierOutageEnabled && (
        <div className="mb-6 p-4 rounded-xl bg-rose-500/10 border border-rose-500/40 flex items-center justify-between gap-4">
          <div className="flex items-center gap-3">
            <ShieldAlert className="h-5 w-5 text-rose-400 shrink-0" />
            <div className="text-sm text-rose-200">
              <strong>Chaos Mode Active:</strong> ShippingConsumer is throwing
              simulated 503 Carrier API outages. New orders will retry and route
              to <span className="font-mono">inventory.events.dlt</span>.
            </div>
          </div>
          <Link
            href="/dlt"
            className="shrink-0 px-3 py-1.5 rounded-lg bg-rose-500/20 hover:bg-rose-500/30 text-rose-200 text-xs font-medium border border-rose-500/40"
          >
            Inspect DLT →
          </Link>
        </div>
      )}

      {/* KPI Cards */}
      <div className="grid grid-cols-2 lg:grid-cols-5 gap-4 mb-6">
        <KpiCard
          label="Total Orders"
          value={metrics?.totalOrders ?? 0}
          sub={`${metrics?.inProgressOrders ?? 0} in-flight`}
          icon={<RefreshCw className="h-4 w-4 text-indigo-400" />}
        />
        <KpiCard
          label="Fulfilled"
          value={metrics?.completedOrders ?? 0}
          sub={`${metrics?.cancelledOrders ?? 0} compensated`}
          icon={<CheckCircle2 className="h-4 w-4 text-emerald-400" />}
        />
        <KpiCard
          label="Available Stock"
          value={metrics?.totalAvailableUnits ?? 0}
          sub={`${metrics?.totalReservedUnits ?? 0} reserved`}
          icon={<Boxes className="h-4 w-4 text-cyan-400" />}
        />
        <KpiCard
          label="Outbox Lag"
          value={metrics?.pendingOutboxEvents ?? 0}
          sub="Pending relay"
          icon={<Terminal className="h-4 w-4 text-amber-400" />}
        />
        <KpiCard
          label="Pending DLT"
          value={metrics?.pendingDltEvents ?? 0}
          sub="Requires replay"
          highlight={(metrics?.pendingDltEvents ?? 0) > 0}
          icon={<AlertTriangle className="h-4 w-4 text-rose-400" />}
        />
      </div>

      {/* Main Split: Recent Orders + Live Kafka SSE Stream */}
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-6">
        {/* Recent Orders */}
        <div className="lg:col-span-7 rounded-2xl bg-[#111827] border border-slate-800 overflow-hidden flex flex-col">
          <div className="px-5 py-4 border-b border-slate-800 flex items-center justify-between">
            <div>
              <h2 className="font-semibold text-white">Recent Orders</h2>
              <p className="text-xs text-slate-400">
                Click any row to inspect its Kafka Saga timeline
              </p>
            </div>
            <Link
              href="/orders"
              className="text-xs text-indigo-400 hover:text-indigo-300 font-medium"
            >
              View All →
            </Link>
          </div>

          <div className="overflow-x-auto flex-1">
            <table className="w-full text-left text-sm">
              <thead className="bg-slate-900/60 text-xs uppercase text-slate-400">
                <tr>
                  <th className="px-4 py-3">Customer</th>
                  <th className="px-4 py-3">City</th>
                  <th className="px-4 py-3">Total</th>
                  <th className="px-4 py-3">Status</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-800/70">
                {orders.length === 0 ? (
                  <tr>
                    <td
                      colSpan={4}
                      className="px-4 py-12 text-center text-slate-500 text-sm"
                    >
                      No orders yet. Click <strong>New Order</strong> or{" "}
                      <strong>Fire 15 Concurrent Orders</strong> to watch Kafka
                      in action.
                    </td>
                  </tr>
                ) : (
                  orders.map((order) => (
                    <tr
                      key={order.id}
                      onClick={() => setSelectedOrderId(order.id)}
                      className="hover:bg-slate-800/40 cursor-pointer transition"
                    >
                      <td className="px-4 py-3">
                        <div className="font-medium text-slate-200">
                          {order.customerName}
                        </div>
                        <div className="text-[11px] font-mono text-slate-500">
                          {order.id.slice(0, 8)}…
                        </div>
                      </td>
                      <td className="px-4 py-3 text-slate-400 text-xs">
                        {order.shippingCity}
                      </td>
                      <td className="px-4 py-3 font-mono text-slate-200 text-xs">
                        ${Number(order.totalAmount).toLocaleString()}
                      </td>
                      <td className="px-4 py-3">
                        <OrderStatusBadge status={order.status} />
                      </td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
        </div>

        {/* Live Kafka Stream */}
        <div className="lg:col-span-5 rounded-2xl bg-[#111827] border border-slate-800 overflow-hidden flex flex-col max-h-[540px]">
          <div className="px-5 py-4 border-b border-slate-800 flex items-center justify-between">
            <div>
              <h2 className="font-semibold text-white">Live Kafka Stream</h2>
              <p className="text-xs text-slate-400">
                Real-time Server-Sent Events across topics
              </p>
            </div>
            <span className="text-[11px] font-mono text-slate-400">
              {events.length} events
            </span>
          </div>

          <div className="p-4 space-y-2.5 overflow-y-auto flex-1">
            {events.length === 0 ? (
              <div className="py-12 text-center text-slate-500 text-sm">
                Waiting for Kafka events...
              </div>
            ) : (
              events.map((ev) => (
                <div
                  key={ev.id}
                  onClick={() =>
                    ev.aggregateId.length === 36
                      ? setSelectedOrderId(ev.aggregateId)
                      : undefined
                  }
                  className="p-3 rounded-xl bg-slate-900/70 border border-slate-800/90 hover:border-slate-700 cursor-pointer transition"
                >
                  <div className="flex items-center justify-between gap-2 mb-1">
                    <span
                      className={`px-2 py-0.5 rounded text-[10px] font-mono font-semibold border ${severityColor(
                        ev.severity
                      )}`}
                    >
                      {ev.eventType}
                    </span>
                    <span className="text-[11px] font-mono text-slate-500">
                      {ev.topic}
                    </span>
                  </div>
                  <p className="text-xs text-slate-300">{ev.summary}</p>
                  <div className="mt-1 flex items-center justify-between text-[10px] font-mono text-slate-500">
                    <span>key: {ev.aggregateId.slice(0, 12)}</span>
                    <span>{new Date(ev.timestamp).toLocaleTimeString()}</span>
                  </div>
                </div>
              ))
            )}
          </div>
        </div>
      </div>

      <CreateOrderModal
        open={modalOpen}
        products={products}
        onClose={() => setModalOpen(false)}
        onCreated={loadSnapshot}
      />

      <OrderDetailDrawer
        orderId={selectedOrderId}
        onClose={() => setSelectedOrderId(null)}
      />
    </AppShell>
  );
}

function KpiCard({
  label,
  value,
  sub,
  icon,
  highlight = false,
}: {
  label: string;
  value: number;
  sub: string;
  icon: React.ReactNode;
  highlight?: boolean;
}) {
  return (
    <div
      className={`p-4 rounded-2xl border ${
        highlight
          ? "bg-rose-500/10 border-rose-500/40"
          : "bg-[#111827] border-slate-800"
      }`}
    >
      <div className="flex items-center justify-between text-xs text-slate-400 mb-2">
        <span>{label}</span>
        {icon}
      </div>
      <div className="text-2xl font-bold text-white font-mono">
        {value.toLocaleString()}
      </div>
      <div className="text-xs text-slate-500 mt-1">{sub}</div>
    </div>
  );
}
