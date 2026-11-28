import type { Metadata } from "next";
import "./globals.css";

export const metadata: Metadata = {
  title: "FulfillStream — Event-Driven Order Fulfillment Engine",
  description:
    "Real-time Order Saga, Warehouse Inventory, and Kafka Dead Letter Queue Control Tower",
};

export default function RootLayout({
  children,
}: Readonly<{
  children: React.ReactNode;
}>) {
  return (
    <html lang="en" className="dark">
      <body className="min-h-screen antialiased">{children}</body>
    </html>
  );
}
