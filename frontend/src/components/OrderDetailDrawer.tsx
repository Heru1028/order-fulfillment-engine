"use client";

import { useEffect, useState } from "react";
import { X, Truck, CheckCircle2, Clock, XCircle, Package } from "lucide-react";
import { api } from "@/lib/api";
import { OrderDetailResponse } from "@/lib/types";
import { OrderStatusBadge } from "./StatusBadge";

export function OrderDetailDrawer({
  orderId,
  onClose,
}: {
  orderId: string | null;
  onClose: () => void;
}) {
  const [detail, setDetail] = useState<OrderDetailResponse | null>(null);
  const [loading, setLoading] = useState(false);

  useEffect(() => {
    if (!orderId) return;
    setLoading(true);
    api
      .getOrderDetail(orderId)
      .then(setDetail)
      .finally(() => setLoading(false));
  }, [orderId]);

  if (!orderId) return null;

  return (
    <div className="fixed inset-0 z-50 flex justify-end bg-black/60 backdrop-blur-xs">
      <div className="w-full max-w-xl bg-[#0f172a] border-l border-slate-800 h-full overflow-y-auto p-6 shadow-2xl">
        <div className="flex items-center justify-between pb-4 border-b border-slate-800">
          <div>
            <h2 className="text-lg font-semibold text-white">
              Order Saga Inspector
            </h2>
            <p className="text-xs font-mono text-slate-400 mt-0.5">{orderId}</p>
          </div>
          <button
            onClick={onClose}
            className="p-2 rounded-lg text-slate-400 hover:text-white hover:bg-slate-800"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        {loading || !detail ? (
          <div className="py-16 text-center text-slate-400 text-sm">
            Loading saga timeline...
          </div>
        ) : (
          <div className="mt-5 space-y-6">
            <div className="flex items-center justify-between p-4 rounded-xl bg-slate-900/80 border border-slate-800">
              <div>
                <div className="text-sm font-medium text-white">
                  {detail.order.customerName}
                </div>
                <div className="text-xs text-slate-400">
                  {detail.order.customerEmail} • {detail.order.shippingCity}
                </div>
              </div>
              <div className="text-right">
                <OrderStatusBadge status={detail.order.status} />
                <div className="text-sm font-semibold text-white mt-1">
                  ${Number(detail.order.totalAmount).toLocaleString()}
                </div>
              </div>
            </div>

            {detail.order.failureReason && (
              <div className="p-3.5 rounded-xl bg-rose-500/10 border border-rose-500/30 text-rose-300 text-xs">
                <strong>Compensation Reason:</strong> {detail.order.failureReason}
              </div>
            )}

            {detail.shipment && (
              <div className="p-4 rounded-xl bg-emerald-500/10 border border-emerald-500/30 space-y-1.5">
                <div className="flex items-center gap-2 text-emerald-300 text-sm font-medium">
                  <Truck className="h-4 w-4" />
                  <span>Shipment Dispatched</span>
                </div>
                <div className="grid grid-cols-2 gap-2 text-xs text-slate-300 pt-1">
                  <div>
                    <span className="text-slate-400">Tracking:</span>{" "}
                    <span className="font-mono text-white">
                      {detail.shipment.trackingNumber}
                    </span>
                  </div>
                  <div>
                    <span className="text-slate-400">Carrier:</span>{" "}
                    {detail.shipment.carrier}
                  </div>
                  <div>
                    <span className="text-slate-400">Warehouse:</span>{" "}
                    <span className="font-mono">
                      {detail.shipment.warehouseCode}
                    </span>
                  </div>
                  <div>
                    <span className="text-slate-400">Dispatched:</span>{" "}
                    {new Date(detail.shipment.dispatchedAt).toLocaleTimeString()}
                  </div>
                </div>
              </div>
            )}

            <div>
              <h3 className="text-xs font-semibold uppercase tracking-wider text-slate-400 mb-3">
                Line Items
              </h3>
              <div className="space-y-2">
                {detail.order.items.map((item) => (
                  <div
                    key={item.id}
                    className="flex items-center justify-between p-3 rounded-lg bg-slate-900/60 border border-slate-800/80 text-sm"
                  >
                    <div className="flex items-center gap-2.5">
                      <Package className="h-4 w-4 text-indigo-400" />
                      <div>
                        <div className="text-slate-200 font-medium">
                          {item.productName}
                        </div>
                        <div className="text-xs font-mono text-slate-400">
                          {item.sku} × {item.quantity}
                        </div>
                      </div>
                    </div>
                    <div className="font-mono text-slate-200">
                      ${(Number(item.unitPrice) * item.quantity).toFixed(2)}
                    </div>
                  </div>
                ))}
              </div>
            </div>

            <div>
              <h3 className="text-xs font-semibold uppercase tracking-wider text-slate-400 mb-3">
                Kafka Saga Timeline
              </h3>
              <div className="relative pl-6 space-y-4 before:absolute before:left-2.5 before:top-2 before:bottom-2 before:w-px before:bg-slate-800">
                {detail.timeline.map((step) => {
                  const isError = step.stage === "COMPENSATION";
                  const isComplete = step.stage === "COMPLETE";
                  return (
                    <div key={step.id} className="relative">
                      <div
                        className={`absolute -left-6 top-0.5 h-5 w-5 rounded-full flex items-center justify-center ${
                          isError
                            ? "bg-rose-500/20 text-rose-400"
                            : isComplete
                            ? "bg-emerald-500/20 text-emerald-400"
                            : "bg-indigo-500/20 text-indigo-400"
                        }`}
                      >
                        {isError ? (
                          <XCircle className="h-3.5 w-3.5" />
                        ) : isComplete ? (
                          <CheckCircle2 className="h-3.5 w-3.5" />
                        ) : (
                          <Clock className="h-3.5 w-3.5" />
                        )}
                      </div>
                      <div className="p-3 rounded-lg bg-slate-900/70 border border-slate-800">
                        <div className="flex items-center justify-between gap-2">
                          <span className="text-xs font-mono font-semibold text-indigo-300">
                            {step.eventType}
                          </span>
                          <span className="text-[11px] text-slate-500">
                            {new Date(step.occurredAt).toLocaleTimeString()}
                          </span>
                        </div>
                        <p className="text-xs text-slate-300 mt-1">
                          {step.message}
                        </p>
                      </div>
                    </div>
                  );
                })}
              </div>
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
