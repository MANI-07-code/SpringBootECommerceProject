import { test, expect, type Page } from "@playwright/test";
import { readFileSync, mkdirSync } from "node:fs";
import { homedir } from "node:os";
import { randomBytes } from "node:crypto";
const accounts = JSON.parse(
  readFileSync(homedir() + "/.codex/forma-p5-local/accounts.json", "utf8"),
);
const button = (p: Page, name: string) =>
  p.getByRole("button", { name, exact: true });
const link = (p: Page, name: string) =>
  p.getByRole("link", { name, exact: true });
async function login(p: Page, u: { username: string; password: string }) {
  await p.goto("/signin");
  await p.getByLabel("Username").fill(u.username);
  await p.getByLabel("Password").fill(u.password);
  await button(p, "Sign in").click();
  await expect(button(p, "Sign out")).toBeVisible();
}
async function shot(p: Page, name: string) {
  if (!process.env.CAPTURE) return;
  mkdirSync("../docs/phase5", { recursive: true });
  await p.waitForLoadState("networkidle");
  await p
    .locator(".session a:first-child")
    .evaluateAll((nodes) =>
      nodes.forEach((n) => ((n as HTMLElement).style.visibility = "hidden")),
    );
  await p.screenshot({ path: "../docs/phase5/" + name + ".png" });
}
test("collection, dark mode and mobile layout", async ({ page: p }) => {
  await p.goto("/");
  await expect(p.locator(".card")).toHaveCount(8);
  await expect
    .poll(() =>
      p
        .locator(".photo")
        .evaluateAll((imgs) =>
          imgs.every((i) => (i as HTMLImageElement).naturalWidth > 0),
        ),
    )
    .toBe(true);
  await shot(p, "store");
  await p.setViewportSize({ width: 390, height: 844 });
  await shot(p, "mobile");
  await button(p, "Toggle theme").click();
  await expect(p.locator("html")).toHaveAttribute("data-theme", "dark");
  expect(await p.evaluate(() => document.body.scrollWidth)).toBeLessThanOrEqual(
    390,
  );
});
test("staff pages and ownership", async ({ page: p }) => {
  await login(p, accounts.seller);
  await expect(p.getByText(/Halo Headphones/)).toBeVisible();
  await expect(p.getByText(/Field Satchel/)).toHaveCount(0);
  await shot(p, "seller");
  await p.goto("/admin");
  await expect(p.getByText("Access denied")).toBeVisible();
  await button(p, "Sign out").click();
  await expect(link(p, "Sign in")).toBeVisible();
  await login(p, accounts.admin);
  await expect(p.getByText(/Sales by order/)).toBeVisible();
  await shot(p, "admin");
});
test("customer, fulfilment, verified review and partial return", async ({
  page: p,
  browser,
}) => {
  const username = "qa" + randomBytes(4).toString("hex"),
    password = randomBytes(12).toString("hex");
  p.on("dialog", (d) => d.accept());
  await p.goto("/signup");
  await p.getByLabel("Username").fill(username);
  await p.getByLabel("Email").fill(username + "@example.test");
  await p.getByLabel("Password").fill(password);
  await button(p, "Create account").click();
  await expect(p).toHaveURL(/signin/);
  await login(p, { username, password });
  await p.goto("/seller");
  await expect(p.getByText("Access denied")).toBeVisible();
  await p.getByLabel("Search products").fill("Halo");
  await p.getByLabel("Search products").press("Enter");
  await expect(p.locator(".card")).toHaveCount(1);
  await button(p, "Save to wishlist").click();
  await expect(button(p, "Remove from wishlist")).toBeVisible();
  await link(p, "Wishlist").click();
  await p.getByRole("heading", { name: "Halo Headphones" }).click();
  await button(p, "+").click();
  await button(p, "Add Halo Headphones to cart").click();
  await expect(p.getByText("Added to cart")).toBeVisible();
  await link(p, "Cart").click();
  await link(p, "Checkout").click();
  await p.getByText("New address").click();
  for (const [name, v] of Object.entries({
    building: "Block A",
    street: "South Street",
    city: "Trichy",
    state: "Tamil Nadu",
    country: "India",
    pincode: "620001",
  }))
    await p.locator("input[name=" + name + "]").fill(v);
  await button(p, "Save address").click();
  await p.locator("input[name=address]").check();
  await p.getByLabel("Coupon").fill("SAVE10");
  await button(p, "Place COD order").click();
  await expect(p.getByText(/SAVE10 · saved/)).toBeVisible();
  const id = p.url().split("/orders/")[1].split("?")[0];
  const s = await browser.newPage();
  s.on("dialog", (d) => d.accept());
  await login(s, accounts.seller);
  await s.goto("/seller/orders");
  const row = s.locator("article").filter({ hasText: "Order #" + id + " ·" });
  for (const status of [
    "processing",
    "shipped",
    "out for delivery",
    "delivered",
  ])
    await row.getByText("Mark " + status, { exact: true }).click();
  await expect(row.getByRole("heading")).toContainText("delivered");
  await s.close();
  await p.reload();
  await expect(p.getByText(/Internal shipment/)).toBeVisible();
  const dl = p.waitForEvent("download");
  await button(p, "Download invoice").click();
  expect(
    readFileSync(await (await dl).path())
      .subarray(0, 4)
      .toString(),
  ).toBe("%PDF");
  await p.getByText("Write review").click();
  await p.getByLabel("Comment").fill("Comfortable daily listening");
  await button(p, "Save review").click();
  await expect(
    p.getByRole("status").filter({ hasText: "Saved" }),
  ).toBeVisible();
  await p.getByText("Request return").click();
  await p.getByLabel("Reason").fill("Unneeded second unit");
  await button(p, "Submit return").click();
  await expect(p.getByText(/REQUESTED/)).toBeVisible();
  const a = await browser.newPage();
  a.on("dialog", (d) => d.accept());
  await login(a, accounts.admin);
  await a.goto("/admin/orders");
  const order = a.locator("article").filter({ hasText: "Order #" + id + " ·" });
  await order.getByText("Returns & evidence").click();
  await order.getByText("APPROVED", { exact: true }).click();
  await expect(order.getByText(/Return #.*APPROVED/)).toBeVisible();
  const evidence = async (kind: string, amount: string) => {
    await order
      .getByLabel(/Receipt reference/)
      .fill("DEMO" + randomBytes(6).toString("hex").toUpperCase());
    await order.getByLabel("Verified amount").fill(amount);
    await order.getByText("Record " + kind + " evidence").click();
  };
  await evidence("collection", "7484");
  await expect(order.getByText(/COLLECTED/)).toBeVisible();
  await order.getByText("Receive and restock").click();
  await expect(order.getByText(/MANUAL/)).toBeVisible();
  await evidence("refund", "3742");
  await expect(order.getByText(/COMPLETED/)).toBeVisible();
  await a.close();
  await p.goto("/account");
  await p.getByText("Edit review").click();
  await p.getByLabel("Comment").fill("Updated after use");
  await button(p, "Save review").click();
  await expect(p.getByText("Updated after use")).toBeVisible();
  await button(p, "Delete review").click();
  await expect(p.getByText("No reviews here.")).toBeVisible();
  await p.context().clearCookies({ name: "shop_session" });
  await p.reload();
  await expect(button(p, "Sign out")).toBeVisible();
  await p.context().clearCookies();
  await p.reload();
  await expect(p).toHaveURL(/signin/);
});
