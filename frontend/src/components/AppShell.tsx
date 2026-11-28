"use client";

import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import {
  Activity,
  AlertTriangle,
  Boxes,
  ExternalLink,
  LogOut,
  PackageCheck,
  Radio,
  Workflow,
} from "lucide-react";
import { clearAuth, getStoredToken, getStoredUser } from "@/lib/api";
import { AuthUser } from "@/lib/types";

const NAV_ITEMS = [
  { href: "/", label: "Control Tower", icon: Activity },
  { href: "/orders", label: "Orders & Sagas", icon: PackageCheck },
  { href: "/inventory", label: "Warehouse Inventory", icon: Boxes },
  { href: "/dlt", label: "DLT & Replay", icon: AlertTriangle },
];

export function AppShell({
  children,
  sseConnected,
  pendingDlt = 0,
}: {
  children: React.ReactNode;
  sseConnected?: boolean;
  pendingDlt?: number;
}) {
  const pathname = usePathname();
  const router = useRouter();
  const [user, setUser] = useState<AuthUser | null>(null);
  const [ready, setReady] = useState(false);

  useEffect(() => {
    const token = getStoredToken();
    if (!token) {
      router.replace("/login");
      return;
    }
    setUser(getStoredUser());
    setReady(true);
  }, [router]);

  const handleLogout = () => {
    clearAuth();
    router.replace("/login");
  };

  if (!ready) {
    return (
      <div className="min-h-screen flex items-center justify-center bg-[#090d16] text-slate-400">
        Loading Operations Control Tower...
      </div>
    );
  }

  return (
    <div className="min-h-screen flex flex-col bg-[#090d16] text-slate-100">
      <header className="sticky top-0 z-30 border-b border-slate-800/80 bg-[#0c1220]/90 backdrop-blur">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 h-16 flex items-center justify-between gap-4">
          <div className="flex items-center gap-6">
            <Link href="/" className="flex items-center gap-2.5">
              <div className="h-9 w-9 rounded-lg bg-gradient-to-br from-indigo-500 to-cyan-500 flex items-center justify-center shadow-lg shadow-indigo-500/20">
                <Workflow className="h-5 w-5 text-white" />
              </div>
              <div>
                <div className="font-semibold tracking-tight text-white leading-none">
                  FulfillStream
                </div>
                <div className="text-[11px] text-slate-400 mt-0.5">
                  Kafka Event-Driven Ops
                </div>
              </div>
            </Link>

            <nav className="hidden md:flex items-center gap-1">
              {NAV_ITEMS.map(({ href, label, icon: Icon }) => {
                const active = pathname === href;
                return (
                  <Link
                    key={href}
                    href={href}
                    className={`flex items-center gap-2 px-3 py-2 rounded-lg text-sm font-medium transition ${
                      active
                        ? "bg-indigo-500/15 text-indigo-300 border border-indigo-500/30"
                        : "text-slate-400 hover:text-slate-100 hover:bg-slate-800/60"
                    }`}
                  >
                    <Icon className="h-4 w-4" />
                    <span>{label}</span>
                    {href === "/dlt" && pendingDlt > 0 && (
                      <span className="ml-1 px-1.5 py-0.5 text-[11px] rounded-full bg-rose-500/20 text-rose-300 border border-rose-500/40">
                        {pendingDlt}
                      </span>
                    )}
                  </Link>
                );
              })}
            </nav>
          </div>

          <div className="flex items-center gap-3">
            {sseConnected !== undefined && (
              <div
                className={`hidden sm:flex items-center gap-1.5 px-2.5 py-1 rounded-full text-xs border ${
                  sseConnected
                    ? "bg-emerald-500/10 text-emerald-300 border-emerald-500/30"
                    : "bg-slate-800 text-slate-400 border-slate-700"
                }`}
              >
                <Radio
                  className={`h-3.5 w-3.5 ${
                    sseConnected ? "animate-pulse text-emerald-400" : ""
                  }`}
                />
                <span>{sseConnected ? "SSE Live" : "Connecting..."}</span>
              </div>
            )}

            <a
              href="http://localhost:8085"
              target="_blank"
              rel="noreferrer"
              className="hidden lg:inline-flex items-center gap-1 px-2.5 py-1.5 rounded-lg text-xs text-slate-300 bg-slate-800/80 hover:bg-slate-800 border border-slate-700/80 transition"
            >
              <span>Kafka UI</span>
              <ExternalLink className="h-3 w-3" />
            </a>

            {user && (
              <div className="flex items-center gap-2 pl-2 border-l border-slate-800">
                <div className="text-right hidden sm:block">
                  <div className="text-xs font-medium text-slate-200">
                    {user.fullName}
                  </div>
                  <div className="text-[11px] text-slate-400">{user.role}</div>
                </div>
                <button
                  onClick={handleLogout}
                  title="Sign out"
                  className="p-2 rounded-lg text-slate-400 hover:text-white hover:bg-slate-800 transition"
                >
                  <LogOut className="h-4 w-4" />
                </button>
              </div>
            )}
          </div>
        </div>
      </header>

      <main className="flex-1 max-w-7xl w-full mx-auto px-4 sm:px-6 py-6">
        {children}
      </main>
    </div>
  );
}
