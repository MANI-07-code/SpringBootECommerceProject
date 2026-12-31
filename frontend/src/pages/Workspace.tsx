import { useState } from "react";
import { NavLink, useParams } from "react-router-dom";
import {
  BarChart,
  Bar,
  Tooltip,
  XAxis,
  YAxis,
  ResponsiveContainer,
} from "recharts";
import { api } from "../api/client";
import {
  useData,
  useCategories,
  useAction,
  Pending,
  Photo,
  Field,
  Form,
  money,
  label,
} from "../shared";
import type { Case, Dispatch, Product, Values } from "../types";
import { Reviews } from "./Customer";
function Inventory() {
  const [after, set] = useState(0),
    q = useData<Product[]>("/workspace/products?after=" + after),
    cats = useCategories(),
    { run } = useAction();
  function edit(p?: Product) {
    const path = "/admin/products/" + p?.productId;
    return (
      <details>
        <summary>{p ? "Edit product" : "New product"}</summary>
        <Form
          submit="Save product"
          question="Save pricing and inventory?"
          onSave={(v) =>
            api(
              p ? path : "/admin/categories/" + v.category + "/product",
              p ? "PUT" : "POST",
              {
                productName: v.productName,
                description: v.description,
                quantity: +v.quantity,
                price: +v.price,
                discount: +v.discount,
              },
            )
          }
        >
          {!p && (
            <label>
              Category
              <select name="category" required>
                {cats.data?.map((c) => (
                  <option value={c.categoryId} key={c.categoryId}>
                    {c.categoryName}
                  </option>
                ))}
              </select>
            </label>
          )}
          <Field
            title="Product name"
            name="productName"
            value={p?.productName}
          />
          <Field
            title="Description"
            name="description"
            value={p?.description}
          />
          {(["price", "discount", "quantity"] as const).map((k) => (
            <Field
              key={k}
              name={k}
              title={k === "discount" ? "Discount %" : k}
              type="number"
              value={p?.[k] ?? 0}
              min={0}
              max={k === "discount" ? 100 : undefined}
            />
          ))}
        </Form>
        {p && (
          <>
            <Form
              submit="Upload image"
              question="Replace image?"
              onSave={(v) => {
                const data = new FormData();
                data.append("image", v.image);
                return api("/products/" + p.productId + "/image", "PUT", data);
              }}
            >
              <label>
                Product image
                <input
                  required
                  type="file"
                  name="image"
                  accept="image/jpeg,image/png"
                />
              </label>
            </Form>
            <button
              onClick={() =>
                run(
                  () => api(path, "DELETE"),
                  "Deleted",
                  "Delete this product?",
                )
              }
            >
              Delete product
            </button>
          </>
        )}
      </details>
    );
  }
  return (
    <>
      <Pending q={cats} />
      {edit()}
      <Pending q={q} />
      {q.data?.map((p) => (
        <article className="panel" key={p.productId}>
          <div className="line item">
            <Photo p={p} />
            <b>
              #{p.productId} {p.productName}
            </b>
            {money(p.specialPrice)} · {p.quantity} units
          </div>
          {edit(p)}
        </article>
      ))}
      {q.data?.length === 50 && (
        <button onClick={() => set(q.data![49].productId)}>
          Next products
        </button>
      )}
    </>
  );
}
function Categories() {
  const cats = useCategories(),
    { run } = useAction();
  return (
    <>
      <Pending q={cats} />
      <Form
        submit="Add category"
        onSave={(v) => api("/public/categories", "POST", v)}
      >
        <Field name="categoryName" title="New category" />
      </Form>
      {cats.data?.map((c) => (
        <details key={c.categoryId}>
          <summary>{c.categoryName}</summary>
          <Form
            submit="Rename"
            question="Rename category?"
            onSave={(v) => api("/public/categories/" + c.categoryId, "PUT", v)}
          >
            <Field name="categoryName" title="Name" value={c.categoryName} />
          </Form>
          <button
            onClick={() =>
              run(
                () => api("/admin/categories/" + c.categoryId, "DELETE"),
                "Deleted",
                "Delete category?",
              )
            }
          >
            Delete
          </button>
        </details>
      ))}
    </>
  );
}
type Offer = {
  offer: {
    code: string;
    amount: number;
    kind: string;
    expires: string;
    cap: number;
    minimum: number;
  };
  active: boolean;
};
function Coupons() {
  const [after, set] = useState(""),
    q = useData<Offer[]>("/admin/coupons?after=" + after),
    { run } = useAction();
  return (
    <>
      <details>
        <summary>New coupon</summary>
        <Form
          submit="Create coupon"
          question="Activate offer?"
          onSave={(v) =>
            api("/admin/coupons", "POST", {
              ...v,
              code: v.code.toUpperCase(),
              expires: new Date(v.expires).toISOString(),
            })
          }
        >
          <Field name="code" title="Code" />
          <label>
            Kind
            <select name="kind">
              <option>PERCENT</option>
              <option>FIXED</option>
            </select>
          </label>
          {["amount", "minimum", "cap", "globalLimit", "customerLimit"].map(
            (k) => (
              <Field key={k} type="number" min={0} name={k} title={k} />
            ),
          )}
          <Field name="expires" title="Expires (local)" type="datetime-local" />
        </Form>
      </details>
      <Pending q={q} />
      {q.data?.map(({ offer: o, active }) => (
        <div key={o.code} className="panel row">
          <div>
            <b>
              {o.code} · {o.kind === "FIXED" ? money(o.amount) : o.amount + "%"}
            </b>
            <p>
              Minimum {money(o.minimum)} · Cap {money(o.cap)} · Ends{" "}
              {new Date(o.expires).toLocaleString()}
            </p>
          </div>
          <button
            onClick={() =>
              run(
                () =>
                  api("/admin/coupons/" + o.code + "?active=" + !active, "PUT"),
                "Updated",
                "Change coupon availability?",
              )
            }
          >
            {active ? "Disable" : "Enable"}
          </button>
        </div>
      ))}
      {q.data?.length === 50 && (
        <button onClick={() => set(q.data![49].offer.code)}>More</button>
      )}
    </>
  );
}
function Evidence({
  path,
  amount,
  refund = false,
}: {
  path: string;
  amount: number;
  refund?: boolean;
}) {
  return (
    <Form
      submit={refund ? "Record refund evidence" : "Record collection evidence"}
      question="Confirm verified offline evidence. This only records the transaction."
      onSave={(v) =>
        api(path, "POST", { reference: v.reference, amount: Number(v.amount) })
      }
    >
      <p>Evidence only · No funds move here. Expected {money(amount)}</p>
      <Field
        name="reference"
        title="Receipt reference (8–80 uppercase letters, digits, _ or -)"
        min={8}
        max={80}
      />
      <Field type="number" name="amount" title="Verified amount" min={0} />
    </Form>
  );
}
function Manage({ o }: { o: Dispatch }) {
  const base = "/admin/orders/" + o.id,
    cash = base + "/cash",
    cod = o.method === "COD" && o.status === "DELIVERED",
    cases = useData<Case[]>(base + "/returns"),
    proof = useData<{ reference: string; amount: number; kind: string }[]>(
      cash,
      cod,
    ),
    { run } = useAction();
  return (
    <>
      <Pending q={cases} />
      {cases.data?.length === 0 && <p>No return requests</p>}
      {cases.data?.map((c) => (
        <section key={c.id}>
          <h3>
            Return #{c.id} · {c.state}
          </h3>
          <p>
            Product #{c.productId} × {c.units} · {c.reason} · {c.refund}{" "}
            {c.amount != null && money(c.amount)}
          </p>
          <div className="line">
            {(c.state === "REQUESTED"
              ? ["APPROVED", "REJECTED"]
              : c.state === "APPROVED"
                ? ["RECEIVED", "RECEIVED?restock=true"]
                : []
            ).map((s) => (
              <button
                key={s}
                onClick={() =>
                  run(
                    () => api(base + "/returns/" + c.id + "/" + s, "POST"),
                    "Updated",
                    "Confirm " + s + "?",
                  )
                }
              >
                {s.includes("?") ? "Receive and restock" : s}
              </button>
            ))}
          </div>
          {cod && o.payment === "PAID" && c.refund === "MANUAL" && (
            <Evidence
              path={cash + "/refunds/" + c.id}
              refund
              amount={c.amount!}
            />
          )}
        </section>
      ))}
      {cod && (
        <>
          <Pending q={proof} />
          {proof.data?.map((x) => (
            <p key={x.reference}>
              {x.kind} · {x.reference} · {money(x.amount)}
            </p>
          ))}
          {o.payment === "DUE" && <Evidence path={cash} amount={o.total} />}
        </>
      )}
    </>
  );
}
const next: Values = {
  CONFIRMED: "PROCESSING",
  PROCESSING: "SHIPPED",
  SHIPPED: "OUT_FOR_DELIVERY",
  OUT_FOR_DELIVERY: "DELIVERED",
};
function Orders({ admin }: { admin: boolean }) {
  const [before, set] = useState(0),
    [open, show] = useState(0),
    q = useData<Dispatch[]>("/workspace/orders?before=" + before),
    { run, busy } = useAction();
  return (
    <>
      <Pending q={q} />
      {q.data?.length === 0 && "No orders."}
      {q.data?.map((o) => (
        <article key={o.id} className="panel">
          <div className="row">
            <h3>
              Order #{o.id} · {label(o.status)}
            </h3>
            <b>{money(o.total)}</b>
          </div>
          <p>{o.items.map((i) => i.name + " × " + i.units).join(", ")}</p>
          <p>
            {o.method} · {o.payment} · {o.address}
          </p>
          <div className="line">
            {next[o.status] && (
              <button
                disabled={busy}
                onClick={() =>
                  run(
                    () =>
                      api(
                        "/orders/" + o.id + "/status/" + next[o.status],
                        "POST",
                      ),
                    "Status updated",
                    "Confirm " + next[o.status] + "?",
                  )
                }
              >
                Mark {label(next[o.status])}
              </button>
            )}
            {admin && (
              <button
                className="soft"
                onClick={() => show(open === o.id ? 0 : o.id)}
              >
                Returns & evidence
              </button>
            )}
          </div>
          {open === o.id && <Manage o={o} />}
        </article>
      ))}
      {q.data?.length === 50 && (
        <button onClick={() => set(q.data![49].id)}>Older orders</button>
      )}
    </>
  );
}
function Reconciliation() {
  const [after, set] = useState(0),
    q = useData<Record<string, string | number | boolean>[]>(
      "/admin/reconciliation?after=" + after,
    );
  return (
    <>
      <Pending q={q} />
      {!q.data?.length && "No open items."}
      {q.data?.map((o) => (
        <article className="panel" key={String(o.orderId)}>
          {Object.entries(o).map(([k, v]) => (
            <div className="row" key={k}>
              <b>{k}</b>
              {String(v ?? "—")}
            </div>
          ))}
        </article>
      ))}
      {q.data?.length === 50 && (
        <button onClick={() => set(Number(q.data![49].orderId))}>More</button>
      )}
    </>
  );
}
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
function Analytics() {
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
                <BarChart data={s.daily}>
                  <XAxis dataKey="order_date" />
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
export default function Workspace({ admin = false }: { admin?: boolean }) {
  const { page } = useParams(),
    tabs: Record<string, React.ReactNode> = {
      ...(admin
        ? {
            overview: <Analytics />,
            categories: <Categories />,
            coupons: <Coupons />,
            reviews: <Reviews admin />,
            reconciliation: <Reconciliation />,
          }
        : {}),
      products: <Inventory />,
      orders: <Orders admin={admin} />,
    },
    active = page || Object.keys(tabs)[0];
  return (
    <div className="work">
      <aside>
        <small>{admin ? "ADMINISTRATOR" : "SELLER"}</small>
        {Object.keys(tabs).map((k) => (
          <NavLink
            key={k}
            className={active === k ? "active" : ""}
            to={(admin ? "/admin/" : "/seller/") + k}
          >
            {k}
          </NavLink>
        ))}
      </aside>
      <section>
        <h1>{active}</h1>
        {tabs[active] ?? "Page unavailable"}
      </section>
    </div>
  );
}
