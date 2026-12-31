import { useState, useEffect, lazy, Suspense } from "react";
import { createRoot } from "react-dom/client";
import {
  BrowserRouter,
  Routes,
  Route,
  Link,
  useLocation,
  useNavigate,
} from "react-router-dom";
import {
  QueryClientProvider,
  QueryClient,
  useQuery,
} from "@tanstack/react-query";
import { Heart, ShoppingBag, UserRound, Moon, Sun, Search } from "lucide-react";
import "@fontsource-variable/dm-sans";
import "./style.css";
import { api, current } from "./api/client";
import {
  Session,
  useShop,
  Gate,
  has,
  Pending,
  Empty,
  useAction,
} from "./shared";
import { forms, Auth } from "./features/Auth";
import { Bag, OrderPage, Account, useCart } from "./pages/Customer";
import { Store, ProductPage, Wishlist } from "./pages/Store";
const Workspace = lazy(() => import("./pages/Workspace"));
const qc = new QueryClient({
  defaultOptions: { queries: { retry: false, staleTime: 15000 } },
});
import { listenForSession, setSession } from "./api/session";
function Header() {
  const { user } = useShop(),
    nav = useNavigate(),
    { run } = useAction(),
    loc = useLocation(),
    cart = useCart(),
    [dark, set] = useState(localStorage.theme === "dark");
  useEffect(() => {
    document.documentElement.dataset.theme = localStorage.theme = dark
      ? "dark"
      : "light";
  }, [dark]);
  useEffect(() => {
    window.scrollTo(0, 0);
  }, [loc]);
  return (
    <header>
      <div className="wrap">
        <Link className="brand" to="/">
          <svg width="34" height="34" viewBox="0 0 34 34" fill="#fc5720">
            <path d="M0 33V14Q0 1 13 1H34L28 10H14Q9 10 9 15V27Z" />
            <path d="M12 26V16Q12 13 15 13H28L22 22H18Z" />
          </svg>
          Forma
        </Link>
        <form
          className="search"
          onSubmit={(e) => {
            e.preventDefault();
            nav(
              "/shop?" +
                new URLSearchParams({
                  q: String(new FormData(e.currentTarget).get("q")).trim(),
                }),
            );
          }}
        >
          <Search />
          <input
            key={loc.search}
            name="q"
            aria-label="Search products"
            placeholder="Search products…"
            defaultValue={new URLSearchParams(loc.search).get("q") || ""}
          />
        </form>
        <nav className="line">
          <button
            className="bare"
            aria-label="Toggle theme"
            onClick={() => set(!dark)}
          >
            {dark ? <Sun /> : <Moon />}
          </button>
          <Link to="/wishlist" aria-label="Wishlist">
            <Heart />
          </Link>
          <Link to="/cart" aria-label="Cart">
            <ShoppingBag />
            {cart.data?.products.length || ""}
          </Link>
          <Link
            to={user ? "/account" : "/signin"}
            aria-label={user ? "Account" : "Sign in"}
          >
            <UserRound />
            {user ? "" : "Sign in"}
          </Link>
        </nav>
      </div>
      {user && (
        <div className="wrap session">
          <Link to="/account">{user.username}</Link>
          {has(user, "ADMIN") && <Link to="/admin">Admin</Link>}
          {has(user, "SELLER") && <Link to="/seller">Seller</Link>}
          <button
            className="bare"
            onClick={() =>
              run(async () => {
                await api("/auth/signout", "POST");
                setSession(qc, null);
                nav("/");
              })
            }
          >
            Sign out
          </button>
        </div>
      )}
    </header>
  );
}
function App() {
  useEffect(() => listenForSession(qc), []);
  const q = useQuery({ queryKey: ["session"], queryFn: current }),
    [msg, notice] = useState("");
  useEffect(() => {
    if (msg) {
      const timer = setTimeout(() => notice(""), 4500);
      return () => clearTimeout(timer);
    }
  }, [msg]);
  useEffect(() => {
    function expire() {
      if (qc.getQueryData(["session"])) {
        setSession(qc, null);
        notice("Session expired. Sign in again.");
      }
    }
    window.addEventListener("forma-expired", expire);
    return () => window.removeEventListener("forma-expired", expire);
  }, []);
  if (q.isPending || q.error)
    return (
      <>
        <Pending q={q} />
        {q.error && <button onClick={() => q.refetch()}>Retry</button>}
      </>
    );
  return (
    <Session.Provider value={{ user: q.data, notice }}>
      <Header />
      <main className="wrap">
        <Suspense fallback="Loading…">
          <Routes key={q.data?.id ?? "guest"}>
            <Route path="/" element={<Store home />} />
            <Route path="/shop" element={<Store />} />
            <Route path="/products/:id" element={<ProductPage />} />
            {Object.keys(forms).map((k) => (
              <Route
                path={"/" + k}
                key={k}
                element={<Auth key={k} mode={k as keyof typeof forms} />}
              />
            ))}
            {Object.entries({
              account: <Account />,
              wishlist: <Wishlist />,
              cart: <Bag />,
              checkout: <Bag checkout />,
              "orders/:id": <OrderPage />,
            }).map(([k, v]) => (
              <Route key={k} path={"/" + k} element={<Gate>{v}</Gate>} />
            ))}
            {["admin", "seller"].map((k) => (
              <Route
                key={k}
                path={"/" + k + "/:page?"}
                element={
                  <Gate role={k.toUpperCase()}>
                    <Workspace admin={k === "admin"} />
                  </Gate>
                }
              />
            ))}
            <Route path="*" element={<Empty title="Page not found" />} />
          </Routes>
        </Suspense>
      </main>
      {msg && (
        <button className="toast" role="status" onClick={() => notice("")}>
          {msg}
        </button>
      )}
    </Session.Provider>
  );
}
createRoot(document.getElementById("root")!).render(
  <QueryClientProvider client={qc}>
    <BrowserRouter>
      <App />
    </BrowserRouter>
  </QueryClientProvider>,
);
