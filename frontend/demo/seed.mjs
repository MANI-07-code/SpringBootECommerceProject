import { execFileSync } from "node:child_process";
import { randomBytes, randomUUID } from "node:crypto";
import { readFileSync, writeFileSync, mkdirSync } from "node:fs";
import { homedir } from "node:os";
import { join } from "node:path";
import { PNG } from "pngjs";
const docker = (...args) =>
  execFileSync("docker", args, { encoding: "utf8" }).trim();
if (
  docker("port", "forma-p5-app-1", "18091/tcp") !== "127.0.0.1:18149" ||
  docker("exec", "forma-p5-app-1", "printenv", "SHOP_MAIL") !== "false"
)
  throw Error("Expected isolated offline stack");
function session() {
  const jar = new Map();
  return async function call(path, body, method = body ? "POST" : "GET") {
    const headers = {};
    if (method !== "GET") {
      const t = await call("/auth/csrf");
      headers[t.header] = t.token;
      headers["Idempotency-Key"] = randomUUID();
    }
    headers.cookie = Array.from(jar, ([k, v]) => k + "=" + v).join("; ");
    if (body && !(body instanceof FormData)) {
      headers["Content-Type"] = "application/json";
      body = JSON.stringify(body);
    }
    const r = await fetch("http://127.0.0.1:18149/api" + path, {
      method,
      body,
      headers,
      redirect: "error",
    });
    for (const cookie of r.headers.getSetCookie()) {
      const [name, ...v] = cookie.split(";")[0].split("=");
      jar.set(name, v.join("="));
    }
    const s = await r.text();
    if (!r.ok)
      throw Error(
        path +
          " " +
          r.status +
          " " +
          (path.startsWith("/auth") ? "" : s.slice(0, 200)),
      );
    return s && r.headers.get("content-type")?.includes("json")
      ? JSON.parse(s)
      : s;
  };
}
const probe = session();
try {
  await probe("/public/products");
  throw Error("Requires empty catalog");
} catch (e) {
  if (!e.message.includes("No products created")) throw e;
}
const dir = join(homedir(), ".codex", "forma-p5-local");
mkdirSync(dir, { recursive: true, mode: 0o700 });
const accounts = Object.fromEntries(
  ["admin", "seller", "customer", "second", "buyer"].map((k) => [
    k,
    {
      username: k + randomBytes(3).toString("hex"),
      password: randomBytes(18).toString("hex"),
    },
  ]),
);
writeFileSync(join(dir, "accounts.json"), JSON.stringify(accounts, null, 2), {
  flag: "wx",
  mode: 0o600,
});
const clients = {};
for (const [key, user] of Object.entries(accounts)) {
  const call = (clients[key] = session());
  await call("/auth/signup", {
    ...user,
    email: user.username + "@example.test",
  });
  if (!["customer", "buyer"].includes(key))
    execFileSync(
      "docker",
      [
        "exec",
        "-i",
        "forma-p5-mysql-1",
        "bash",
        "-c",
        'MYSQL_PWD="$MYSQL_PASSWORD" mysql -ushop_it -D shop_app',
      ],
      {
        input:
          "INSERT INTO user_role(user_id,role_id) SELECT u.user_id,r.role_id FROM users u CROSS JOIN roles r WHERE u.user_name='" +
          user.username +
          "' AND r.role_name='ROLE_" +
          (key === "admin" ? "ADMIN" : "SELLER") +
          "';",
      },
    );
  await call("/auth/signin", user);
}
const { admin, seller, customer, second } = clients;
const cats = [];
for (const categoryName of [
  "Audio",
  "Living",
  "Travel",
  "Photography",
  "Footwear",
])
  cats.push((await admin("/public/categories", { categoryName })).categoryId);
for (const code of ["SAVE10", "WELCOME"])
  await admin("/admin/coupons", {
    code,
    kind: "PERCENT",
    amount: 10,
    minimum: 100,
    cap: 500,
    expires: new Date(Date.now() + 31536000000).toISOString(),
    globalLimit: 500,
    customerLimit: 10,
  });
const sheet = PNG.sync.read(
    readFileSync(new URL("./products.png", import.meta.url)),
  ),
  w = Math.floor(sheet.width / 3),
  h = Math.floor(sheet.height / 3);
const ids = [];
for (const [i, [productName, c, price, discount, description]] of [
  [
    "Halo Headphones",
    0,
    4990,
    20,
    "Soft over-ear cushions and a satin champagne finish for long listening sessions.",
  ],
  [
    "Pop Mini Speaker",
    0,
    2490,
    0,
    "A compact portable speaker with a woven grille in vivid tangerine.",
  ],
  [
    "Orbit Table Lamp",
    1,
    3990,
    15,
    "A polished dome reflects warm light onto your desk or bedside table.",
  ],
  [
    "Transit Daypack",
    2,
    2990,
    0,
    "A streamlined black backpack with room for your daily essentials.",
  ],
  ["Alpine Bottle", 2, 1290, 10, "Forest green steel with an easy carry loop."],
  [
    "Frame Instant Camera",
    3,
    6990,
    0,
    "Capture a moment in a pocket-sized print with this ivory instant camera.",
  ],
  [
    "Dune Ceramic Mug",
    1,
    790,
    0,
    "A generous handle and a glossy cobalt glaze for slow mornings.",
  ],
  [
    "Pace Sneakers",
    4,
    3490,
    25,
    "Light grey trainers with soft cushioning and layered panels.",
  ],
  [
    "Field Satchel",
    2,
    4590,
    0,
    "A structured tan satchel for everyday travel.",
  ],
].entries()) {
  const owner = i === 8 ? second : seller;
  const { productId } = await owner(
    "/admin/categories/" + cats[c] + "/product",
    { productName, description, quantity: i === 8 ? 3 : 50, price, discount },
  );
  ids.push(productId);
  const tile = new PNG({ width: w, height: h });
  PNG.bitblt(sheet, tile, (i % 3) * w, Math.floor(i / 3) * h, w, h, 0, 0);
  const data = new FormData();
  data.append(
    "image",
    new Blob([PNG.sync.write(tile)], { type: "image/png" }),
    "item.png",
  );
  await owner("/products/" + productId + "/image", data, "PUT");
}
const { addressId } = await customer("/addresses", {
  street: "South Street",
  building: "Block A",
  city: "Trichy",
  state: "Tamil Nadu",
  country: "India",
  pincode: "620001",
});
for (const [i, n] of [4, 4, 2, 0].entries()) {
  const productId = ids[i];
  await customer("/carts/products/" + productId + "/quantity/2", null, "POST");
  const { orderId } = await customer("/order/users/payments/COD", {
    addressId,
  });
  for (const s of [
    "PROCESSING",
    "SHIPPED",
    "OUT_FOR_DELIVERY",
    "DELIVERED",
  ].slice(0, n))
    await seller("/orders/" + orderId + "/status/" + s, null, "POST");
  if (n === 4) {
    await customer("/reviews/" + productId, {
      rating: 5 - i,
      comment: i
        ? "Great sound for the size."
        : "Comfortable even after a long train ride.",
    });
    await customer("/orders/" + orderId + "/returns", {
      productId,
      units: 1,
      reason: "Extra item no longer needed",
    });
  }
}
console.log("Demo ready");
