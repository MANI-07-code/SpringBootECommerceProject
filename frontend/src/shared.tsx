import {
  createContext,
  useContext,
  useState,
  useRef,
  type ReactNode,
} from "react";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { Link, Navigate, useLocation } from "react-router-dom";
import { PackageOpen, Heart, ArrowRight } from "lucide-react";
import { api, ApiError } from "./api/client";
import type { User, Product, Saved, Category, Values } from "./types";
export const Session = createContext<{
  user: User | null;
  notice: (s: string) => void;
}>({ user: null, notice: () => {} });
export const useShop = () => useContext(Session);
export const money = (n: number) =>
  Intl.NumberFormat("en-IN", {
    style: "currency",
    currency: "INR",
    minimumFractionDigits: Number.isInteger(n) ? 0 : 2,
  }).format(n);
export const label = (s: string) => s.replaceAll("_", " ").toLowerCase();
export const has = (user: User | null, role: string) =>
  user?.roles.includes("ROLE_" + role);
export function Gate({
  role,
  children,
}: {
  role?: string;
  children: ReactNode;
}) {
  const { user } = useShop(),
    l = useLocation();
  if (!user)
    return (
      <Navigate replace to="/signin" state={{ from: l.pathname + l.search }} />
    );
  if (role && !has(user, role)) return <Empty title="Access denied" />;
  return children;
}
export function useData<T>(path: string, enabled = true) {
  const { user } = useShop();
  return useQuery({
    queryKey: [path, user?.id],
    enabled,
    queryFn: () => api<T>(path),
  });
}
export function useCategories() {
  return useQuery({
    queryKey: ["categories"],
    queryFn: async () => {
      const rows: Category[] = [];
      for (let i = 0; ; i++) {
        try {
          const page = await api<{
            content: Category[];
            lastPage: boolean;
            totalpages: number;
          }>("/public/categories?pageSize=100&pageNumber=" + i);
          rows.push(...page.content);
          if (
            page.lastPage ||
            page.content.length < 100 ||
            i + 1 >= page.totalpages
          )
            return rows;
        } catch (e) {
          if (e instanceof ApiError && e.message.includes("No category"))
            return rows;
          throw e;
        }
      }
    },
  });
}
export function useAction() {
  const qc = useQueryClient(),
    { notice } = useShop(),
    lock = useRef(false),
    [busy, set] = useState(false);
  async function run(
    work: () => Promise<unknown>,
    success = "",
    question = "",
  ) {
    if (lock.current || (question && !window.confirm(question))) return;
    set(true);
    lock.current = true;
    try {
      await work();
      await qc.invalidateQueries({
        predicate: (q) => q.queryKey[0] !== "session",
      });
      if (success) notice(success);
    } catch (e) {
      notice(e instanceof Error ? e.message : "Something went wrong");
    } finally {
      lock.current = false;
      set(false);
    }
  }
  return { busy, run };
}
export function Pending({
  q,
}: {
  q: { isPending: boolean; error: Error | null };
}) {
  return q.error ? (
    <p className="error" role="alert">
      {q.error.message}
    </p>
  ) : q.isPending ? (
    <div role="status" className="skeleton">
      Loading…
    </div>
  ) : null;
}
export function Empty({ title }: { title: string }) {
  return (
    <div className="empty">
      <PackageOpen size={36} />
      <h2>{title}</h2>
      <Link className="btn" to="/shop">
        Shop the collection <ArrowRight />
      </Link>
    </div>
  );
}
export function Photo({ p }: { p: Pick<Product, "image" | "productName"> }) {
  const [bad, fail] = useState("");
  return p.image && p.image !== "default.png" && bad !== p.image ? (
    <img
      loading="lazy"
      decoding="async"
      className="photo"
      alt={p.productName}
      src={"/api/public/images/" + encodeURIComponent(p.image)}
      onError={() => fail(p.image)}
    />
  ) : (
    <div className="placeholder">
      <PackageOpen />
      Image unavailable
    </div>
  );
}
export function useSaved() {
  const { user } = useShop();
  return useQuery({
    queryKey: ["saved", user?.id],
    enabled: !!user,
    queryFn: async () => {
      const result: Saved[] = [];
      for (;;) {
        const rows = await api<Saved[]>(
          "/wishlist?after=" + (result.at(-1)?.productId ?? 0),
        );
        result.push(...rows);
        if (rows.length < 50) return result;
      }
    },
  });
}
export function Save({ id }: { id: number }) {
  const { user } = useShop(),
    q = useSaved(),
    { run, busy } = useAction(),
    saved = q.data?.some((s) => s.productId === id),
    l = useLocation();
  return user ? (
    <button
      className="icon"
      disabled={busy || !q.data}
      aria-label={saved ? "Remove from wishlist" : "Save to wishlist"}
      onClick={() =>
        run(
          () => api("/wishlist/" + id, saved ? "DELETE" : "POST"),
          saved ? "Removed from wishlist" : "Saved to wishlist",
        )
      }
    >
      <Heart fill={saved ? "currentColor" : "none"} />
    </button>
  ) : (
    <Link
      className="icon"
      to="/signin"
      aria-label="Save to wishlist"
      state={{ from: l.pathname + l.search }}
    >
      <Heart />
    </Link>
  );
}
export function Form({
  children,
  onSave,
  submit,
  question,
}: {
  children: ReactNode;
  onSave: (v: Values) => Promise<unknown>;
  submit: string;
  question?: string;
}) {
  const { run, busy } = useAction();
  return (
    <form
      className="fields"
      onSubmit={(e) => {
        e.preventDefault();
        const v = Object.fromEntries(new FormData(e.currentTarget)) as Values;
        void run(() => onSave(v), "Saved", question);
      }}
    >
      {children}
      <button disabled={busy}>{busy ? "Saving…" : submit}</button>
    </form>
  );
}
export function Field({
  name,
  title,
  value,
  type = "text",
  min,
  max,
  optional = false,
  pattern,
}: {
  name: string;
  title: string;
  value?: string | number;
  type?: string;
  min?: number;
  max?: number;
  optional?: boolean;
  pattern?: string;
}) {
  return (
    <label>
      {title}
      <input
        name={name}
        pattern={pattern}
        type={type}
        defaultValue={value}
        required={!optional}
        minLength={min}
        maxLength={max}
        min={min}
        max={max}
        step={
          type === "number"
            ? [
                "quantity",
                "rating",
                "units",
                "globalLimit",
                "customerLimit",
              ].includes(name)
              ? 1
              : 0.01
            : undefined
        }
      />
    </label>
  );
}
