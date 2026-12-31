import { useState } from "react";
import { label, Field, Pending, useData } from "../shared";
import {
  BarChart,
  Bar,
  Tooltip,
  XAxis,
  YAxis,
  ResponsiveContainer,
} from "recharts";
type Stats = {
  customers: number;
  sellers: number;
  products: number;
  orders: number;
  cancellations: number;
  daily: {
    order_date: string;
    net_collected: number;
    delivered_sales: number;
  }[];
} & Record<
  "statuses" | "bestSellers" | "lowStock" | "refunds" | "returns",
  Record<string, string | number>[]
>;
export default function Analytics() {
  const date = (days: number) =>
    new Date(Date.now() - days * 86400000).toISOString().slice(0, 10);
  const [range, set] = useState({ from: date(29), to: date(0) }),
    q = useData<Stats>("/admin/analytics?" + new URLSearchParams(range)),
    s = q.data;
  return (
    <>
      <form
        className="line"
        onSubmit={(e) => {
          e.preventDefault();
          const v = new FormData(e.currentTarget);
          set({ from: String(v.get("from")), to: String(v.get("to")) });
        }}
      >
        <Field name="from" type="date" title="From" value={range.from} />
        <Field name="to" type="date" title="To" value={range.to} />
        <button>Apply dates</button>
      </form>
      <Pending q={q} />
      {s && (
        <>
          <div className="metrics">
            {(
              [
                "customers",
                "sellers",
                "products",
                "orders",
                "cancellations",
              ] as const
            ).map((k) => (
              <div key={k} className="panel">
                {k}
                <h2>{s[k]}</h2>
              </div>
            ))}
          </div>
          <section className="panel">
            <h2>Sales by order date · INR</h2>
            <p>Delivered sales in orange · Net collected in blue</p>
            {s.daily.length ? (
              <ResponsiveContainer width="100%" height={260}>
                <BarChart data={s.daily} maxBarSize={80}>
                  <XAxis
                    dataKey="order_date"
                    tickFormatter={(date: string) => date.slice(0, 10)}
                  />
                  <YAxis />
                  <Tooltip contentStyle={{ color: "#151924" }} />
                  <Bar dataKey="delivered_sales" fill="#f56428" />
                  <Bar dataKey="net_collected" fill="#477be7" />
                </BarChart>
              </ResponsiveContainer>
            ) : (
              "No sales in range"
            )}
          </section>
          <div className="metrics">
            {(
              [
                "statuses",
                "bestSellers",
                "lowStock",
                "returns",
                "refunds",
              ] as const
            ).map((k) => (
              <section className="panel" key={k}>
                <h3>{k.replace(/[A-Z]/g, (x) => " " + x.toLowerCase())}</h3>
                {s[k].length
                  ? s[k].map((row, i) => (
                      <p key={i}>
                        {Object.entries(row)
                          .map(([key, v]) => label(key) + " " + v)
                          .join(" · ")}
                      </p>
                    ))
                  : "None"}
              </section>
            ))}
          </div>
        </>
      )}
    </>
  );
}
