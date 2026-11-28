"use client";

import { useCallback, useEffect, useState } from "react";
import { PlusCircle, RefreshCw, ShieldCheck } from "lucide-react";
import { AppShell } from "@/components/AppShell";
import { api } from "@/lib/api";
import { Product } from "@/lib/types";

export default function InventoryPage() {
  const [products, setProducts] = useState<Product[]>([]);
  const [loading, setLoading] = useState(true);
  const [restockingId, setRestockingId] = useState<string | null>(null);

  const loadInventory = useCallback(async () => {
    setLoading(true);
    try {
      setProducts(await api.listInventory());
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadInventory();
  }, [loadInventory]);

  const handleRestock = async (productId: string, qty: number) => {
    setRestockingId(productId);
    try {
      await api.restockProduct(productId, qty);
      await loadInventory();
    } finally {
      setRestockingId(null);
    }
  };

  return (
    <AppShell>
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4 mb-6">
        <div>
          <h1 className="text-2xl font-bold text-white">Warehouse Inventory</h1>
          <p className="text-sm text-slate-400">
            Protected by PostgreSQL JPA <span className="font-mono">@Version</span>{" "}
            optimistic locking to prevent overselling under concurrent Kafka
            bursts
          </p>
        </div>

        <button
          onClick={loadInventory}
          className="inline-flex items-center gap-2 px-3.5 py-2 rounded-xl bg-slate-800 hover:bg-slate-700 text-slate-200 text-sm border border-slate-700 transition self-start"
        >
          <RefreshCw className="h-4 w-4" />
          <span>Refresh</span>
        </button>
      </div>

      <div className="rounded-2xl bg-[#111827] border border-slate-800 overflow-hidden">
        <div className="overflow-x-auto">
          <table className="w-full text-left text-sm">
            <thead className="bg-slate-900/70 text-xs uppercase text-slate-400">
              <tr>
                <th className="px-4 py-3">SKU</th>
                <th className="px-4 py-3">Product</th>
                <th className="px-4 py-3">Warehouse</th>
                <th className="px-4 py-3">Unit Price</th>
                <th className="px-4 py-3">Available</th>
                <th className="px-4 py-3">Reserved</th>
                <th className="px-4 py-3">Lock Version</th>
                <th className="px-4 py-3 text-right">Action</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-800/70">
              {loading ? (
                <tr>
                  <td colSpan={8} className="px-4 py-12 text-center text-slate-500">
                    Loading warehouse inventory...
                  </td>
                </tr>
              ) : (
                products.map((p) => (
                  <tr key={p.id} className="hover:bg-slate-800/30 transition">
                    <td className="px-4 py-3 font-mono text-xs text-cyan-300">
                      {p.sku}
                    </td>
                    <td className="px-4 py-3">
                      <div className="font-medium text-slate-200">{p.name}</div>
                      <div className="text-xs text-slate-500">{p.category}</div>
                    </td>
                    <td className="px-4 py-3 font-mono text-xs text-slate-300">
                      {p.warehouseCode}
                    </td>
                    <td className="px-4 py-3 font-mono text-xs text-slate-300">
                      ${Number(p.unitPrice).toLocaleString()}
                    </td>
                    <td className="px-4 py-3">
                      <span
                        className={`font-mono font-semibold ${
                          p.availableQty < 10
                            ? "text-rose-400"
                            : "text-emerald-400"
                        }`}
                      >
                        {p.availableQty}
                      </span>
                    </td>
                    <td className="px-4 py-3 font-mono text-amber-300">
                      {p.reservedQty}
                    </td>
                    <td className="px-4 py-3">
                      <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded bg-slate-800 text-slate-300 font-mono text-xs border border-slate-700">
                        <ShieldCheck className="h-3 w-3 text-indigo-400" />v
                        {p.version}
                      </span>
                    </td>
                    <td className="px-4 py-3 text-right">
                      <button
                        onClick={() => handleRestock(p.id, 25)}
                        disabled={restockingId === p.id}
                        className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-indigo-500/15 hover:bg-indigo-500/25 text-indigo-300 border border-indigo-500/30 text-xs font-medium transition disabled:opacity-50"
                      >
                        <PlusCircle className="h-3.5 w-3.5" />
                        <span>+25 Restock</span>
                      </button>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </div>
    </AppShell>
  );
}
