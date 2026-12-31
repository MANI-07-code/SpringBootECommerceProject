import { useState } from "react";
import {
  Link,
  useNavigate,
  useParams,
  useSearchParams,
} from "react-router-dom";
import { useQuery } from "@tanstack/react-query";
import { api, ApiError, intent } from "../api/client";
import {
  useShop,
  useData,
  useAction,
  Pending,
  Empty,
  Form,
  Field,
  label,
  money,
  Photo,
} from "../shared";
import type { Address, Cart, Order, Case, Review, Values } from "../types";
export function useCart() {
  return useData<Cart>("/carts/users/cart", !!useShop().user);
}
function Addresses({
  pick,
  selected,
}: {
  selected?: number;
  pick?: (n: number) => void;
}) {
  const { user } = useShop(),
    { run } = useAction();
  const q = useQuery({
    queryKey: ["addresses", user?.id],
    queryFn: async () => {
      try {
        return await api<Address[]>("/user/addresses");
      } catch (e) {
        if (e instanceof ApiError && e.message.includes("No addresses"))
          return [];
        throw e;
      }
    },
  });
  function editor(a?: Address) {
    return (
      <details>
        <summary>{a ? "Edit address" : "New address"}</summary>
        <Form
          submit="Save address"
          onSave={(v) =>
            api(
              a ? "/address/" + a.addressId : "/addresses",
              a ? "PUT" : "POST",
              v,
            )
          }
        >
          {(
            [
              "building",
              "street",
              "city",
              "state",
              "country",
              "pincode",
            ] as const
          ).map((k) => (
            <Field
              key={k}
              name={k}
              title={k}
              value={a?.[k]}
              min={k === "pincode" ? 6 : 5}
            />
          ))}
        </Form>
      </details>
    );
  }
  return (
    <section>
      <h2>Delivery addresses</h2>
      <Pending q={q} />
      {q.data?.map((a) => (
        <div className="panel" key={a.addressId}>
          <label>
            {pick && (
              <input
                type="radio"
                name="address"
                checked={selected === a.addressId}
                onChange={() => pick(a.addressId)}
              />
            )}
            {[a.building, a.street, a.city, a.state, a.country, a.pincode].join(
              ", ",
            )}
          </label>
          {editor(a)}
          <button
            className="soft"
            onClick={() =>
              run(
                async () => {
                  await api("/address/" + a.addressId, "DELETE");
                  if (selected === a.addressId) pick?.(0);
                },
                "Address deleted",
                "Delete this address?",
              )
            }
          >
            Delete address
          </button>
        </div>
      ))}
      {editor()}
    </section>
  );
}
export function Bag({ checkout = false }: { checkout?: boolean }) {
  const q = useCart(),
    c = q.data,
    { run, busy } = useAction(),
    [address, pick] = useState(0),
    { user } = useShop(),
    nav = useNavigate();
  async function place(v: Values) {
    const couponCode = v.coupon.trim().toUpperCase(),
      job = intent(
        user!.id,
        c!.cartId,
        address,
        couponCode,
        c!.products
          .map((p) => p.productId + "x" + p.quantity)
          .sort()
          .join(","),
      );
    const order = await api<Order>(
      "/order/users/payments/COD",
      "POST",
      { addressId: address, couponCode: couponCode || undefined },
      job.key,
    );
    job.done();
    nav("/orders/" + order.orderId + "?placed", { replace: true });
  }
  if (!c) return <Pending q={q} />;
  if (!c.products.length) return <Empty title="Your cart is empty" />;
  return (
    <>
      <h1>{checkout ? "Checkout" : "Shopping cart"}</h1>
      <div className="split">
        <section>
          {c.products.map((p) => (
            <div className="line item" key={p.productId}>
              <Photo p={p} />
              <div>
                <h3>{p.productName}</h3>
                {money(p.specialPrice)} × {p.quantity}
                {!checkout && (
                  <div className="line">
                    {["delete", "add"].map((op) => (
                      <button
                        className="icon"
                        aria-label={
                          (op === "add" ? "Increase " : "Decrease ") +
                          p.productName +
                          " quantity"
                        }
                        key={op}
                        disabled={busy || (op === "delete" && p.quantity === 1)}
                        onClick={() =>
                          run(() =>
                            api(
                              "/cart/products/" +
                                p.productId +
                                "/quantity/" +
                                op,
                              "PUT",
                            ),
                          )
                        }
                      >
                        {op === "add" ? "+" : "−"}
                      </button>
                    ))}
                    <button
                      disabled={busy}
                      className="soft"
                      onClick={() =>
                        run(
                          () =>
                            api(
                              "/carts/" + c.cartId + "/product/" + p.productId,
                              "DELETE",
                            ),
                          "Removed",
                          "Remove item?",
                        )
                      }
                    >
                      Remove
                    </button>
                  </div>
                )}
              </div>
            </div>
          ))}
          {checkout && <Addresses selected={address} pick={pick} />}
        </section>
        <aside className="panel">
          <h2>Cart total · {money(c.totalPrice)}</h2>
          {checkout ? (
            <Form
              submit="Place COD order"
              question="Place this cash-on-delivery order at the server price?"
              onSave={(v) =>
                address
                  ? place(v)
                  : Promise.reject(Error("Select a delivery address"))
              }
            >
              <Field name="coupon" title="Coupon (optional)" optional />
              <p>
                Discounts are checked at checkout and shown on your
                confirmation.
              </p>
              <label>
                <input type="radio" defaultChecked name="payment" /> Cash on
                delivery
              </label>
              <label>
                <input type="radio" disabled name="payment" /> Online payment
                unavailable in offline mode
              </label>
            </Form>
          ) : (
            <Link className="btn" to="/checkout">
              Checkout
            </Link>
          )}
        </aside>
      </div>
    </>
  );
}
export function Reviews({ admin = false }: { admin?: boolean }) {
  const [after, set] = useState(0),
    q = useData<Review[]>(
      (admin ? "/admin/reviews" : "/reviews/mine") + "?after=" + after,
    ),
    { run } = useAction();
  return (
    <section>
      <h2>{admin ? "Review moderation" : "Your reviews"}</h2>
      <Pending q={q} />
      {!q.data?.length && "No reviews here."}
      {q.data?.map((r) => (
        <article className="panel" key={r.id}>
          <b>
            {r.name} · {r.rating}/5 · {r.visible ? "Visible" : "Hidden"}
          </b>
          <p>{r.comment}</p>
          {admin ? (
            <button
              onClick={() =>
                run(
                  () =>
                    api(
                      "/admin/reviews/" + r.id + "?visible=" + !r.visible,
                      "PUT",
                    ),
                  "Updated",
                  "Change review visibility?",
                )
              }
            >
              {r.visible ? "Hide" : "Publish"}
            </button>
          ) : (
            <>
              <Rating product={r.productId} review={r} />
              <button
                onClick={() =>
                  run(
                    () => api("/reviews/" + r.id, "DELETE"),
                    "Deleted",
                    "Delete review?",
                  )
                }
              >
                Delete review
              </button>
            </>
          )}
        </article>
      ))}
      {q.data?.length === 50 && (
        <button onClick={() => set(q.data![49].id)}>More reviews</button>
      )}
    </section>
  );
}
function Rating({ product, review }: { product: number; review?: Review }) {
  return (
    <details>
      <summary>{review ? "Edit review" : "Write review"}</summary>
      <Form
        submit="Save review"
        onSave={(v) =>
          api("/reviews/" + (review?.id ?? product), review ? "PUT" : "POST", {
            ...v,
            rating: Number(v.rating),
          })
        }
      >
        <Field
          name="rating"
          title="Rating"
          type="number"
          min={1}
          max={5}
          value={review?.rating ?? 5}
        />
        <Field
          name="comment"
          title="Comment"
          value={review?.comment}
          max={1000}
        />
      </Form>
    </details>
  );
}
export function Account() {
  const q = useData<Order[]>("/orders"),
    { user } = useShop();
  return (
    <>
      <h1>Hello, {user?.username}</h1>
      <nav className="line">
        <Link to="/request-verification">Request verification</Link>
        <Link to="/verify-email">Verify email</Link>
        <Link to="/reset-password">Reset password</Link>
      </nav>
      <div className="split">
        <section>
          <h2>Order history</h2>
          <Pending q={q} />
          {q.data?.length === 0 && "No orders yet."}
          {q.data?.map((o) => (
            <Link
              className="panel row"
              key={o.orderId}
              to={"/orders/" + o.orderId}
            >
              #{o.orderId} · {label(o.orderStatus)}{" "}
              <strong>{money(o.totalAmount)} →</strong>
            </Link>
          ))}
          <Reviews />
        </section>
        <Addresses />
      </div>
    </>
  );
}
export function OrderPage() {
  const [params] = useSearchParams();
  const { id } = useParams(),
    base = "/orders/" + id,
    q = useData<Order>(base),
    o = q.data,
    h = useData<{ occurred: number; status: string }[]>(base + "/history"),
    cases = useData<Case[]>(base + "/returns"),
    tracking = useData<{ trackingReference: string; status: string }>(
      base + "/shipment",
      ["SHIPPED", "OUT_FOR_DELIVERY", "DELIVERED"].includes(
        o?.orderStatus || "",
      ),
    ),
    { run } = useAction();
  async function download() {
    const a = document.createElement("a");
    const file = await api<Blob>(base + "/invoice");
    if (!(file instanceof Blob) || !file.size)
      throw Error("Invoice unavailable");
    a.href = URL.createObjectURL(file);
    a.download = "invoice-" + id + ".pdf";
    a.click();
    setTimeout(() => URL.revokeObjectURL(a.href), 60000);
  }
  if (!o) return <Pending q={q} />;
  return (
    <>
      <Link to="/account">← Account</Link>
      {params.has("placed") && o.orderStatus === "CONFIRMED" && (
        <p role="status">Thank you. Your order is confirmed.</p>
      )}
      <h1>
        Order #{id} · {label(o.orderStatus)}
      </h1>
      <p>{o.deliveryAddress}</p>
      <div className="split">
        <section className="panel">
          {o.orderItems.map((i) => (
            <article key={i.productId}>
              <h3>
                {i.name} × {i.quantity}
              </h3>
              {money(i.unitPrice)} each
              {o.orderStatus === "DELIVERED" && (
                <>
                  <Rating product={i.productId} />
                  <details>
                    <summary>Request return</summary>
                    <Form
                      submit="Submit return"
                      question="Submit this return request?"
                      onSave={(v) =>
                        api(
                          base + "/returns",
                          "POST",
                          {
                            productId: i.productId,
                            units: Number(v.units),
                            reason: v.reason,
                          },
                          crypto.randomUUID(),
                        )
                      }
                    >
                      <Field
                        name="units"
                        type="number"
                        title="Units"
                        min={1}
                        max={i.quantity}
                        value={1}
                      />
                      <Field name="reason" title="Reason" max={500} />
                    </Form>
                  </details>
                </>
              )}
            </article>
          ))}
          {o.couponCode && (
            <p>
              {o.couponCode} · saved {money(o.couponDiscount)}
            </p>
          )}
          <h2>Total {money(o.totalAmount)}</h2>
          <p>
            {o.payment.method} · {label(o.payment.status)}
          </p>
          <div className="line">
            {[
              "CONFIRMED",
              "PROCESSING",
              "SHIPPED",
              "OUT_FOR_DELIVERY",
              "DELIVERED",
            ].includes(o.orderStatus) && (
              <button onClick={() => run(download)}>Download invoice</button>
            )}
            {o.orderStatus === "CONFIRMED" && o.payment.method === "COD" && (
              <button
                onClick={() =>
                  run(
                    () => api(base + "/cancel", "POST"),
                    "Cancelled",
                    "Cancel order?",
                  )
                }
              >
                Cancel order
              </button>
            )}
          </div>
        </section>
        <section>
          <h2>Order timeline</h2>
          <Pending q={h} />
          {h.data?.map((s, i) => (
            <p key={i}>
              {label(s.status)} · {new Date(s.occurred).toLocaleString()}
            </p>
          ))}
          {tracking.isEnabled && <Pending q={tracking} />}
          {tracking.data && (
            <b>
              Internal shipment · {tracking.data.trackingReference} ·{" "}
              {tracking.data.status}
            </b>
          )}
          <Pending q={cases} />
          {cases.data?.map((x) => (
            <p key={x.id}>
              Return #{x.id} · Product {x.productId} × {x.units} · {x.state}{" "}
              {x.refund && " · Refund " + x.refund + " " + money(x.amount ?? 0)}
            </p>
          ))}
        </section>
      </div>
    </>
  );
}
