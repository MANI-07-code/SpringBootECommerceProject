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
  await p.screenshot({
    style: ".toast{visibility:hidden}",
    path: "../docs/phase5/" + name + ".png",
  });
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
  await p.setViewportSize({ width: 1440, height: 900 });
  await shot(p, "store");
  for (const [width, height] of [
    [360, 800],
    [390, 844],
    [768, 1024],
    [1024, 768],
    [1366, 768],
    [1440, 900],
    [1920, 1080],
  ]) {
    await p.setViewportSize({ width, height });
    for (const mode of ["light", "dark"]) {
      await expect(p.locator("html")).toHaveAttribute("data-theme", mode);
      expect(
        await p.evaluate(() => document.documentElement.scrollWidth),
      ).toBeLessThanOrEqual(width);
      if (mode === "dark" && width === 1366) await shot(p, "dark");
      await button(p, "Toggle theme").click();
    }
  }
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
  expect(
    await p.evaluate(() =>
      performance
        .getEntriesByType("resource")
        .some((x) => x.name.includes("/Analytics-")),
    ),
  ).toBe(false);
  await shot(p, "seller");
  await p.goto("/admin");
  await expect(p.getByText("Access denied")).toBeVisible();
  await button(p, "Sign out").click();
  await expect(link(p, "Sign in")).toBeVisible();
  await login(p, accounts.admin);
  await expect(p.getByText(/Sales by order/)).toBeVisible();
  await shot(p, "admin");
  await p.getByLabel("From", { exact: true }).fill("2020-01-01");
  await p.getByLabel("To", { exact: true }).fill("2020-01-02");
  await button(p, "Apply dates").click();
  await expect(p.getByText("No sales in range")).toBeVisible();
  p.on("dialog", (d) => d.accept());
  for (const section of [
    "categories",
    "coupons",
    "reviews",
    "reconciliation",
    "products",
  ]) {
    await p.goto("/admin/" + section, { waitUntil: "networkidle" });
    await expect(p.locator("main .error")).toHaveCount(0);
  }
  await p.goto("/admin/categories");
  const category = "Local" + randomBytes(4).toString("hex");
  await p.getByLabel("New category").fill(category);
  await button(p, "Add category").click();
  await p.getByText(category, { exact: true }).click();
  const detail = p.locator("details").filter({ hasText: category });
  await detail.getByLabel("Name").fill(category + "X");
  await detail.getByText("Rename").click();
  await expect(p.getByText(category + "X", { exact: true })).toBeVisible();
  await detail.getByText("Delete").click();
  await expect(detail).toHaveCount(0);
  await p.goto("/admin/coupons");
  await p.getByText("New coupon").click();
  const code = "A" + randomBytes(4).toString("hex").toUpperCase();
  for (const [k, v] of Object.entries({
    code,
    amount: "5",
    cap: "150",
    minimum: "100",
    globalLimit: "20",
    customerLimit: "1",
    expires: new Date(Date.now() + 864000000).toISOString().slice(0, 16),
  }))
    await p.locator("input[name=" + k + "]").fill(v);
  await button(p, "Create coupon").click();
  const offer = p.locator(".panel").filter({ hasText: code });
  await offer.getByText("Disable").click();
  await expect(offer.getByText("Enable")).toBeVisible();
  await p.goto("/admin/orders");
  await expect(p.getByText(/Order #/).first()).toBeVisible();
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
  await shot(p, "product");
  await button(p, "Increase quantity").click();
  await button(p, "Add Halo Headphones to cart").click();
  await expect(p.getByText("Added to cart")).toBeVisible();
  await link(p, "Cart").click();
  await expect(link(p, "Checkout")).toBeVisible();
  await shot(p, "cart");
  await button(p, "Decrease Halo Headphones quantity").click();
  await expect(button(p, "Decrease Halo Headphones quantity")).toBeDisabled();
  await expect(button(p, "Increase Halo Headphones quantity")).toBeEnabled();
  await button(p, "Increase Halo Headphones quantity").click();
  await expect(button(p, "Decrease Halo Headphones quantity")).toBeEnabled();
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
  await p.getByText("New address").click();
  await shot(p, "checkout");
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
  await a.goto("/admin/reviews");
  const review = a
    .locator("article")
    .filter({ hasText: "Comfortable daily listening" })
    .last();
  await review.getByText("Hide").click();
  await review.getByText("Publish").click();
  await expect(review.getByText("Hide")).toBeVisible();
  await a.goto("/admin/orders");
  const order = a.locator("article").filter({ hasText: "Order #" + id + " ·" });
  await order.getByText("Returns & evidence").click();
  await order.getByText("REJECTED", { exact: true }).click();
  await expect(order.getByText(/Return #.*REJECTED/)).toBeVisible();
  await p.getByLabel("Reason").fill("Corrected return reason");
  await button(p, "Submit return").click();
  await expect(p.getByText(/REJECTED/)).toBeVisible();
  await expect(p.getByText(/REQUESTED/)).toBeVisible();
  await a.reload();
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
  const stock = async () =>
    (await (await p.request.get("/api/public/products/1")).json()).quantity;
  const before = await stock();
  await order.getByText("Receive and restock").click();
  await expect(order.getByText(/MANUAL/)).toBeVisible();
  await expect.poll(stock).toBe(before + 1);
  await evidence("refund", "3742");
  await expect(order.getByText(/COMPLETED/)).toBeVisible();
  await a.close();
  await p.goto("/account");
  await expect(p.getByText("Edit review")).toBeVisible();
  if (process.env.CAPTURE)
    await p.locator("main h1").evaluate((el) => {
      el.textContent = "Hello, Demo customer";
    });
  await shot(p, "account");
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
test("second seller owns only its listings and can maintain a product", async ({
  page: p,
}) => {
  p.on("dialog", (d) => d.accept());
  await login(p, accounts.second);
  await expect(p.getByText(/Field Satchel/)).toBeVisible();
  await expect(p.getByText(/Halo Headphones/)).toHaveCount(0);
  const name = "Travel Tote " + randomBytes(3).toString("hex");
  await p.getByText("New product").click();
  const form = p.locator("details").filter({ hasText: "New product" }).first();
  await form.getByLabel("Product name").fill(name);
  await form.getByLabel("Description").fill("Canvas travel bag");
  await form.getByLabel("price").fill("1490");
  await form.getByLabel("quantity").fill("12");
  await form.getByLabel("Discount %").fill("100");
  expect(
    await form
      .getByLabel("Discount %")
      .evaluate((i: HTMLInputElement) => i.validity.rangeOverflow),
  ).toBe(true);
  await form.getByLabel("Discount %").fill("10");
  await form.getByText("Save product").click();
  const row = p.locator("article").filter({ hasText: name });
  await row.getByText("Edit product").click();
  await row.getByLabel("quantity").fill("8");
  await row.getByText("Save product").click();
  await expect(row).toContainText("8 units");
  await row.getByLabel(/Product image/).setInputFiles({
    name: "demo.png",
    mimeType: "image/png",
    buffer: await (
      await p.request
        .get("/api/public/products/4")
        .then((r) => r.json())
        .then((x) => p.request.get("/api/public/images/" + x.image))
    ).body(),
  });
  await row.getByText("Upload image").click();
  await expect(row.locator("img")).toBeVisible();
  await row.getByText("Delete product").click();
  await expect(row).toHaveCount(0);
  await p.goto("/seller/orders");
  await expect(p.locator("article")).toHaveCount(0);
  await p.goto("/admin");
  await expect(p.getByText("Access denied")).toBeVisible();
});
test("keyboard navigation, account forms and catalog filters", async ({
  page: p,
}) => {
  await p.goto("/");
  await expect(link(p, "Forma")).toBeVisible();
  await p.keyboard.press("Tab");
  await expect(link(p, "Forma")).toBeFocused();
  expect(
    await link(p, "Forma").evaluate((el) => getComputedStyle(el).outlineStyle),
  ).not.toBe("none");
  await link(p, "Audio").click();
  await expect(p.locator(".card")).toHaveCount(2);
  await p.getByLabel("Sort products").selectOption("specialPrice:asc");
  await expect(p.locator(".card").first()).toContainText("Pop Mini Speaker");
  await link(p, "All").click();
  await p.getByText("Next page").click();
  await expect(p.getByText("Previous")).toBeVisible();
  await p.getByLabel("Search products").fill("zznomatcheszz");
  await p.getByLabel("Search products").press("Enter");
  await expect(p.getByText("No matching products")).toBeVisible();
  for (const path of [
    "forgot-password",
    "reset-password",
    "request-verification",
    "verify-email",
  ]) {
    await p.goto("/" + path);
    const form = p.locator("main form");
    await form.getByRole("button").click();
    await expect(form.getByText("Required").first()).toBeVisible();
  }
});
test("sign-out clears other tabs and restores an anonymous route", async ({
  page: p,
}) => {
  await login(p, accounts.buyer);
  const other = await p.context().newPage();
  await other.goto("/account");
  await expect(other.getByText("Order history")).toBeVisible();
  await button(p, "Sign out").click();
  await expect(other).toHaveURL(/signin/);
  await expect(other.getByText("Order history")).toHaveCount(0);
});
