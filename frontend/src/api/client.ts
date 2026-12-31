export class ApiError extends Error {
  constructor(
    public status: number,
    message: string,
  ) {
    super(message);
  }
}
let refreshing: Promise<boolean> | undefined,
  generation = 0;
const send = (path: string, init?: RequestInit) =>
  fetch("/api" + path, { ...init, credentials: "same-origin" });
async function request(
  path: string,
  method: string,
  body?: unknown,
  key?: string,
) {
  const headers = new Headers();
  if (method !== "GET") {
    const token = await send("/auth/csrf");
    if (!token.ok)
      throw new ApiError(
        token.status,
        "Cannot start secure request. Please retry.",
      );
    const pair = await token.json();
    headers.set(pair.header, pair.token);
  }
  if (key) headers.set("Idempotency-Key", key);
  if (body && !(body instanceof FormData))
    headers.set("Content-Type", "application/json");
  return send(path, {
    method,
    headers,
    body:
      body instanceof FormData ? body : body ? JSON.stringify(body) : undefined,
  });
}
function refresh() {
  refreshing ??= request("/auth/refresh", "POST")
    .then((r) => {
      if (r.ok) generation++;
      return r.ok;
    })
    .finally(() => {
      refreshing = undefined;
    });
  return refreshing;
}
export async function api<T = unknown>(
  path: string,
  method = "GET",
  body?: unknown,
  key?: string,
): Promise<T> {
  const epoch = generation;
  let r = await request(path, method, body, key);
  if (
    r.status === 401 &&
    (!path.startsWith("/auth/") || path === "/auth/user")
  ) {
    if (epoch !== generation || (await refresh()))
      r = await request(path, method, body, key);
    if (r.status === 401) window.dispatchEvent(new Event("forma-expired"));
  }
  if (!r.ok) {
    if (r.status >= 500)
      throw new ApiError(
        r.status,
        "Service unavailable. Please try again later.",
      );
    const e = (await r.json().catch(() => ({}))) ?? {};
    const message = [e.message, ...Object.values(e)].find(
      (x) => typeof x === "string" && x.trim(),
    ) as string | undefined;
    throw new ApiError(
      r.status,
      r.status === 403
        ? "Access denied. Check your role or reload the page."
        : r.status === 401
          ? "Please sign in again or check your credentials."
          : r.status === 429
            ? "Too many requests. Please wait a minute."
            : message || "Request failed (" + r.status + ")",
    );
  }
  if (r.headers.get("content-type")?.includes("application/pdf"))
    return (await r.blob()) as T;
  const text = await r.text();
  return (
    text && r.headers.get("content-type")?.includes("json")
      ? JSON.parse(text)
      : text
  ) as T;
}
export async function current() {
  try {
    return await api<import("../types").User>("/auth/user");
  } catch (e) {
    if (e instanceof ApiError && e.status === 401) return null;
    throw e;
  }
}
export function intent(
  user: number,
  cart: number,
  address: number,
  code: string,
  lines = "",
) {
  const id = "forma:cod:" + JSON.stringify([user, cart, address, code, lines]);
  const key = localStorage.getItem(id) || crypto.randomUUID();
  localStorage.setItem(id, key);
  return { key, done: () => localStorage.removeItem(id) };
}
