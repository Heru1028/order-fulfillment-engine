"use client";

import { useCallback, useEffect, useState } from "react";
import { RefreshCw, RotateCcw, Trash2 } from "lucide-react";
import { AppShell } from "@/components/AppShell";
import { DltStatusBadge } from "@/components/StatusBadge";
import { api } from "@/lib/api";
import { DeadLetterEvent } from "@/lib/types";

export default function DltPage() {
  const [events, setEvents] = useState<DeadLetterEvent[]>([]);
  const [loading, setLoading] = useState(true);
  const [busyId, setBusyId] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const loadDlt = useCallback(async () => {
    setLoading(true);
    try {
      setEvents(await api.listDlt());
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadDlt();
  }, [loadDlt]);

  const handleReplay = async (ev: DeadLetterEvent) => {
    setBusyId(ev.id);
    setNotice(null);
    try {
      await api.replayDlt(ev.id);
      setNotice(
        `Replayed event ${ev.eventKey || ev.id} back to ${ev.originalTopic}.`
      );
      await loadDlt();
    } catch (err) {
      setNotice(err instanceof Error ? err.message : "Replay failed");
    } finally {
      setBusyId(null);
    }
  };

  const handleDiscard = async (ev: DeadLetterEvent) => {
    setBusyId(ev.id);
    try {
      await api.discardDlt(ev.id);
      await loadDlt();
    } finally {
      setBusyId(null);
    }
  };

  const formatJson = (raw: string) => {
    try {
      return JSON.stringify(JSON.parse(raw), null, 2);
    } catch {
      return raw;
    }
  };

  const pendingCount = events.filter((e) => e.status === "PENDING").length;

  return (
    <AppShell pendingDlt={pendingCount}>
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4 mb-6">
        <div>
          <h1 className="text-2xl font-bold text-white">
            Dead Letter Topic (DLT) &amp; Replay
          </h1>
          <p className="text-sm text-slate-400">
            Inspect failed Kafka records after retry exhaustion and replay them
            once downstream dependencies recover
          </p>
        </div>

        <button
          onClick={loadDlt}
          className="inline-flex items-center gap-2 px-3.5 py-2 rounded-xl bg-slate-800 hover:bg-slate-700 text-slate-200 text-sm border border-slate-700 transition self-start"
        >
          <RefreshCw className="h-4 w-4" />
          <span>Refresh</span>
        </button>
      </div>

      {notice && (
        <div className="mb-5 p-3.5 rounded-xl bg-emerald-500/10 border border-emerald-500/30 text-emerald-300 text-sm">
          {notice}
        </div>
      )}

      {loading ? (
        <div className="py-16 text-center text-slate-500">
          Loading dead letter events...
        </div>
      ) : events.length === 0 ? (
        <div className="rounded-2xl bg-[#111827] border border-slate-800 p-12 text-center">
          <p className="text-slate-300 font-medium">
            No Dead Letter Events captured yet.
          </p>
          <p className="text-xs text-slate-500 mt-1">
            To demo DLT recovery, toggle <strong>Carrier Outage: ON</strong> in
            Control Tower, create an order, then turn Carrier Outage OFF and
            click <strong>Replay</strong> here.
          </p>
        </div>
      ) : (
        <div className="space-y-4">
          {events.map((ev) => (
            <div
              key={ev.id}
              className="rounded-2xl bg-[#111827] border border-slate-800 p-5 space-y-3"
            >
              <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
                <div className="flex flex-wrap items-center gap-2.5">
                  <DltStatusBadge status={ev.status} />
                  <span className="font-mono text-xs text-rose-300">
                    {ev.dltTopic}
                  </span>
                  <span className="text-xs text-slate-500">→ origin:</span>
                  <span className="font-mono text-xs text-cyan-300">
                    {ev.originalTopic}
                  </span>
                </div>

                <div className="flex items-center gap-2">
                  {ev.status === "PENDING" && (
                    <>
                      <button
                        onClick={() => handleReplay(ev)}
                        disabled={busyId === ev.id}
                        className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-emerald-600/20 hover:bg-emerald-600/30 text-emerald-300 border border-emerald-500/40 text-xs font-medium transition disabled:opacity-50"
                      >
                        <RotateCcw className="h-3.5 w-3.5" />
                        <span>Replay Event</span>
                      </button>
                      <button
                        onClick={() => handleDiscard(ev)}
                        disabled={busyId === ev.id}
                        className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 text-slate-300 border border-slate-700 text-xs font-medium transition disabled:opacity-50"
                      >
                        <Trash2 className="h-3.5 w-3.5" />
                        <span>Discard</span>
                      </button>
                    </>
                  )}
                </div>
              </div>

              <div className="p-3 rounded-lg bg-rose-500/10 border border-rose-500/20 text-xs text-rose-200 font-mono">
                {ev.errorMessage}
              </div>

              <pre className="p-3 rounded-lg bg-slate-950 border border-slate-800 text-xs text-slate-300 overflow-x-auto font-mono">
                {formatJson(ev.payload)}
              </pre>

              <div className="flex items-center justify-between text-[11px] text-slate-500 font-mono">
                <span>key: {ev.eventKey || "null"}</span>
                <span>captured: {new Date(ev.createdAt).toLocaleString()}</span>
              </div>
            </div>
          ))}
        </div>
      )}
    </AppShell>
  );
}
