import { afterEach, expect, it, vi } from "vitest";
import {
  render,
  screen,
  cleanup,
  fireEvent,
  waitFor,
} from "@testing-library/react";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { type ReactNode } from "react";
import { api, intent, current } from "../api/client";
import { Session, Gate, Form } from "../shared";
import { Bag } from "../pages/Customer";
import { Auth } from "../features/Auth";
const ok = (value: unknown = {}) => Response.json(value);
const unauthorized = () => new Response(null, { status: 401 });
const csrf = () => ok({ header: "X-CSRF", token: "one-use" });
function mount(child: ReactNode, role = "USER") {
  const user = role
    ? { username: "sample", roles: ["ROLE_" + role], id: 1 }
    : null;
  render(
    <QueryClientProvider
      client={
        new QueryClient({ defaultOptions: { queries: { retry: false } } })
      }
    >
      <Session.Provider value={{ user, notice: vi.fn() }}>
        <MemoryRouter>
          <Routes>
            <Route path="/" element={child} />
            <Route path="/signin" element="Login required" />
          </Routes>
        </MemoryRouter>
      </Session.Provider>
    </QueryClientProvider>,
  );
}
afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  localStorage.clear();
});
it("sends same-origin cookies, dynamic CSRF and idempotency headers", async () => {
  const fetch = vi
    .fn()
    .mockResolvedValueOnce(csrf())
    .mockResolvedValueOnce(ok());
  vi.stubGlobal("fetch", fetch);
  await api("/order/users/payments/COD", "POST", { addressId: 2 }, "retry");
  expect(fetch.mock.calls[0][0]).toBe("/api/auth/csrf");
  const init = fetch.mock.calls[1][1];
  expect(init.credentials).toBe("same-origin");
  expect(init.headers.get("X-CSRF")).toBe("one-use");
  expect(init.headers.get("Idempotency-Key")).toBe("retry");
});
it("shares refresh and retries concurrent reads only once", async () => {
  let refresh = 0,
    reads = 0;
  vi.stubGlobal("fetch", async (url: string) => {
    if (url.endsWith("csrf")) return csrf();
    if (url.endsWith("refresh")) {
      refresh++;
      return ok();
    }
    return ++reads <= 2 ? unauthorized() : ok();
  });
  await Promise.all([api("/orders"), api("/wishlist")]);
  expect([reads, refresh]).toEqual([4, 1]);
});
it("ends an expired session after one failed retry", async () => {
  const fetch = vi
    .fn()
    .mockResolvedValueOnce(unauthorized())
    .mockResolvedValueOnce(csrf())
    .mockResolvedValueOnce(ok())
    .mockResolvedValueOnce(unauthorized());
  vi.stubGlobal("fetch", fetch);
  expect(await current()).toBeNull();
  expect(fetch).toHaveBeenCalledTimes(4);
});
it("does not refresh on forbidden", async () => {
  const fetch = vi.fn(async () => new Response(null, { status: 403 }));
  vi.stubGlobal("fetch", fetch);
  await expect(api("/admin/analytics")).rejects.toMatchObject({ status: 403 });
  expect(fetch).toHaveBeenCalledOnce();
});
it("surfaces business errors", async () => {
  vi.stubGlobal("fetch", async () =>
    Response.json({ message: "Stock unavailable" }, { status: 400 }),
  );
  await expect(api("/cart")).rejects.toThrow("Stock unavailable");
});
it("separates checkout intents and retires a confirmed key", () => {
  const start = () => intent(1, 2, 3, "SAVE", "1x2"),
    a = start();
  expect(start().key).toBe(a.key);
  expect(intent(1, 2, 3, "SAVE", "1x3").key).not.toBe(a.key);
  expect(intent(1, 2, 4, "SAVE", "1x2").key).not.toBe(a.key);
  a.done();
  expect(start().key).not.toBe(a.key);
});
it.each([
  ["", "Login required"],
  ["SELLER", "Access denied"],
  ["ADMIN", "Restricted report"],
])("gates the report for %s", (role, expected) => {
  mount(<Gate role="ADMIN">Restricted report</Gate>, role);
  expect(screen.getByText(expected)).toBeTruthy();
});
it("rejects a short password before signup", async () => {
  mount(<Auth mode="signup" />);
  fireEvent.change(screen.getByLabelText("Password"), {
    target: { value: "a" },
  });
  fireEvent.click(screen.getByRole("button", { name: "Create account" }));
  expect(await screen.findByText(/Use 6/)).toBeTruthy();
});
it("shows the empty cart", async () => {
  vi.stubGlobal("fetch", async () => ok({ products: [] }));
  mount(<Bag />);
  expect(await screen.findByText("Your cart is empty")).toBeTruthy();
});
it("uses the server total and increments via PUT", async () => {
  const fetch = vi.fn(async (url: string) =>
    url.endsWith("csrf")
      ? csrf()
      : ok({
          products: [
            { productId: 5, productName: "Cup", quantity: 2, specialPrice: 20 },
          ],
          totalPrice: 38,
        }),
  );
  vi.stubGlobal("fetch", fetch);
  mount(<Bag />);
  expect(await screen.findByText(/Cart total · ₹38/)).toBeTruthy();
  fireEvent.click(screen.getByText("+"));
  await waitFor(() =>
    expect(fetch).toHaveBeenCalledWith(
      "/api/cart/products/5/quantity/add",
      expect.objectContaining({ method: "PUT" }),
    ),
  );
});
it("locks duplicate submissions while a request is in flight", () => {
  const save = vi.fn(() => new Promise(() => {}));
  mount(
    <Form submit="Place order" onSave={save}>
      COD
    </Form>,
  );
  const b = screen.getByText("Place order");
  fireEvent.click(b);
  fireEvent.click(b);
  expect(save).toHaveBeenCalledOnce();
});
it("hides internal diagnostics on server errors", async () => {
  vi.stubGlobal("fetch", async () =>
    Response.json({ message: "internal detail" }, { status: 500 }),
  );
  await expect(api("/orders")).rejects.toThrow("Service unavailable");
});
it("drops private queries on a sign-out notification from another tab", async () => {
  const { listenForSession } = await import("../api/session");
  const client = new QueryClient();
  client.setQueryData(["session"], { id: 1 });
  client.setQueryData(["/orders", 1], [1]);
  const stop = listenForSession(client);
  window.dispatchEvent(
    new StorageEvent("storage", { key: "forma:identity-change" }),
  );
  expect(client.getQueryData(["session"])).toBeNull();
  expect(client.getQueryData(["/orders", 1])).toBeUndefined();
  stop();
});
it("preserves the chosen address when deleting another", async () => {
  vi.spyOn(window, "confirm").mockReturnValue(true);
  let rows = [
    { addressId: 1, city: "Chennai" },
    { addressId: 2, city: "Mumbai" },
  ];
  vi.stubGlobal("fetch", async (url: string) => {
    if (url.endsWith("csrf")) return csrf();
    if (url.endsWith("/address/2")) {
      rows = rows.slice(0, 1);
      return ok();
    }
    return ok(
      url.endsWith("addresses")
        ? rows
        : {
            products: [
              {
                productId: 5,
                productName: "Cup",
                quantity: 2,
                specialPrice: 20,
              },
            ],
            totalPrice: 40,
          },
    );
  });
  mount(<Bag checkout />);
  const radio = (await screen.findByLabelText(/Chennai/)) as HTMLInputElement;
  fireEvent.click(radio);
  fireEvent.click(screen.getAllByText("Delete address")[1]);
  await waitFor(() => expect(screen.queryByText(/Mumbai/)).toBeNull());
  expect(radio.checked).toBe(true);
  vi.restoreAllMocks();
});
