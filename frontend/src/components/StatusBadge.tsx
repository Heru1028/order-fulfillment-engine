"use client";

import { OrderStatus } from "@/lib/types";

const ORDER_STYLES: Record<OrderStatus, string> = {
  PENDING: "bg-sky-500/15 text-sky-300 border-sky-500/30",
  INVENTORY_RESERVED: "bg-amber-500/15 text-amber-300 border-amber-500/30",
  SHIPPED: "bg-indigo-500/15 text-indigo-300 border-indigo-500/30",
  COMPLETED: "bg-emerald-500/15 text-emerald-300 border-emerald-500/30",
  CANCELLED: "bg-rose-500/15 text-rose-300 border-rose-500/30",
};

export function OrderStatusBadge({ status }: { status: OrderStatus }) {
  return (
    <span
      className={`inline-flex items-center px-2.5 py-0.5 rounded-full text-xs font-medium border ${
        ORDER_STYLES[status] || "bg-slate-700 text-slate-300 border-slate-600"
      }`}
    >
      {status.replace("_", " ")}
    </span>
  );
}

export function DltStatusBadge({
  status,
}: {
  status: "PENDING" | "REPLAYED" | "DISCARDED";
}) {
  const style =
    status === "PENDING"
      ? "bg-rose-500/15 text-rose-300 border-rose-500/30"
      : status === "REPLAYED"
      ? "bg-emerald-500/15 text-emerald-300 border-emerald-500/30"
      : "bg-slate-700/60 text-slate-400 border-slate-600";

  return (
    <span
      className={`inline-flex items-center px-2.5 py-0.5 rounded-full text-xs font-medium border ${style}`}
    >
      {status}
    </span>
  );
}
