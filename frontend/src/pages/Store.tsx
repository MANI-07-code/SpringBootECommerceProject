import { useState } from "react";
import {
  Link,
  useParams,
  useSearchParams,
  useNavigate,
  useLocation,
} from "react-router-dom";
import { ArrowRight, Plus, ShoppingBag, Star } from "lucide-react";
import { useQuery } from "@tanstack/react-query";
import { api, ApiError } from "../api/client";
import {
  money,
  Save,
  Photo,
  Pending,
  Empty,
  useCategories,
  useData,
  useSaved,
  useAction,
  useShop,
} from "../shared";
import type { Product, Review, Page } from "../types";
function Price({ p }: { p: Product }) {
  return (
    <strong>
      {money(p.specialPrice)} {p.discount > 0 && <del>{money(p.price)}</del>}
    </strong>
  );
}
function Add({ p, units }: { p: Product; units?: number }) {
  const { user } = useShop(),
    { busy, run } = useAction(),
    nav = useNavigate(),
    l = useLocation();
  return (
    <button
      className={units ? "" : "icon"}
      aria-label={"Add " + p.productName + " to cart"}
      disabled={busy || p.quantity < (units ?? 1)}
      onClick={() =>
        user
          ? run(
              () =>
                api(
                  "/carts/products/" +
                    p.productId +
                    "/quantity/" +
                    (units || 1),
                  "POST",
                ),
              "Added to cart",
            )
          : nav("/signin", { state: { from: l.pathname + l.search } })
      }
    >
      {units ? (
        <>
          <ShoppingBag />
          Add to cart
        </>
      ) : (
        <Plus />
      )}
    </button>
  );
}
function Card({ p }: { p: Product }) {
  const to = "/products/" + p.productId;
  return (
    <article className="card">
      <div className="tile">
        <Link to={to}>
          <Photo p={p} />
        </Link>
        {(!p.quantity || p.discount > 0) && (
          <b className="tag">
            {p.quantity ? "-" + p.discount + "%" : "Sold out"}
          </b>
        )}
        <Save id={p.productId} />
      </div>
      <div className="row">
        <div>
          <Link to={to}>
            <h3>{p.productName}</h3>
          </Link>
          <Price p={p} />
          {p.quantity > 0 && p.quantity <= 5 && <p>Only {p.quantity} left</p>}
        </div>
        <Add p={p} />
      </div>
    </article>
  );
}
function Favorite({ id }: { id: number }) {
  const q = useData<Product>("/public/products/" + id);
  return q.data ? <Card p={q.data} /> : <Pending q={q} />;
}
export function Wishlist() {
  const q = useSaved();
  return (
    <>
      <h1>Wishlist</h1>
      <Pending q={q} />
      {q.data?.length === 0 && <Empty title="Save your favourites here" />}
      <div className="grid">
        {q.data?.map((s) => (
          <Favorite key={s.productId} id={s.productId} />
        ))}
      </div>
    </>
  );
}
export function Store({ home = false }: { home?: boolean }) {
  const [params, set] = useSearchParams(),
    cats = useCategories();
  const word = params.get("q") || "",
    cat = Number(params.get("category")) || 0,
    page = Math.max(0, Number(params.get("page")) || 0),
    sort = params.get("sort") || "productId:asc";
  const [by, dir] = sort.split(":");
  const path =
    "/public/" +
    (cat
      ? "categories/" + cat + "/products"
      : "products" + (word ? "/keyword/" + encodeURIComponent(word) : "")) +
    "?" +
    new URLSearchParams({
      pageNumber: String(page),
      pageSize: "8",
      sortBy: by,
      sortOrder: dir,
    });
  const q = useQuery({
    queryKey: [path],
    queryFn: async () => {
      try {
        return await api<Page<Product>>(path);
      } catch (e) {
        if (e instanceof ApiError && e.message.includes("No products"))
          return { content: [], totalPages: 0, totalElements: 0 };
        throw e;
      }
    },
  });
  function change(k: string, v: string) {
    const next = new URLSearchParams(params);
    next.delete("page");
    next.set(k, v);
    set(next);
  }
  return (
    <>
      {home && (
        <section className="hero">
          <small>THE FORMA EDIT</small>
          <h1>
            Everyday,
            <br />
            elevated.
          </h1>
          <Link className="btn" to="/shop">
            Shop collection <ArrowRight />
          </Link>
        </section>
      )}
      <div className="row">
        <h1>
          {word
            ? "Results for “" + word + "”"
            : home
              ? "Featured products"
              : "Shop all"}
        </h1>
        <select
          aria-label="Sort products"
          value={sort}
          onChange={(e) => change("sort", e.target.value)}
        >
          <option value="productId:asc">Featured</option>
          <option value="productId:desc">Newest</option>
          <option value="specialPrice:asc">Price ↑</option>
          <option value="specialPrice:desc">Price ↓</option>
          <option value="discount:desc">Discount</option>
          <option value="productName:asc">Name</option>
        </select>
      </div>
      <Pending q={cats} />
      <nav className="pills">
        {[{ categoryId: 0, categoryName: "All" }, ...(cats.data || [])].map(
          (c) => (
            <Link
              className={!word && cat === c.categoryId ? "active" : ""}
              key={c.categoryId}
              to={c.categoryId ? "/shop?category=" + c.categoryId : "/shop"}
            >
              {c.categoryName}
            </Link>
          ),
        )}
      </nav>
      <Pending q={q} />
      {q.data && !q.data.content.length && (
        <Empty title="No matching products" />
      )}
      <div className="grid">
        {q.data?.content.map((p) => (
          <Card p={p} key={p.productId} />
        ))}
      </div>
      <div className="line">
        {page > 0 && (
          <button onClick={() => change("page", String(page - 1))}>
            Previous
          </button>
        )}
        {q.data && page + 1 < q.data.totalPages && (
          <button onClick={() => change("page", String(page + 1))}>
            Next page <ArrowRight />
          </button>
        )}
      </div>
    </>
  );
}
export function ProductPage() {
  const { id } = useParams(),
    [n, set] = useState(1),
    [after, more] = useState(0),
    path = "/public/products/" + id,
    q = useData<Product>(path),
    p = q.data,
    r = useData<{ average: number; items: Review[] }>(
      path + "/reviews?after=" + after,
    );
  return p ? (
    <>
      <Link to="/shop">← Collection</Link>
      <section key={id} className="split">
        <Photo p={p} />
        <div className="panel">
          <div className="row">
            <h1>{p.productName}</h1>
            <Save id={p.productId} />
          </div>
          <Price p={p} /> {p.discount > 0 && <b> · {p.discount}% off</b>}
          <p>{p.description}</p>
          <p>{p.quantity ? p.quantity + " in stock" : "Sold out"}</p>
          <div className="line">
            <button
              aria-label="Decrease quantity"
              disabled={n <= 1}
              onClick={() => set(n - 1)}
            >
              −
            </button>
            {n}
            <button
              aria-label="Increase quantity"
              disabled={n >= p.quantity}
              onClick={() => set(n + 1)}
            >
              +
            </button>
            <Add p={p} units={n} />
          </div>
        </div>
      </section>
      <h2>
        Reviews <Star /> {r.data?.average || "—"} / 5
      </h2>
      <Pending q={r} />
      {r.data?.items.map((x) => (
        <p key={x.id}>
          <b>{x.rating} / 5</b> · {x.comment}
        </p>
      ))}
      {!r.data?.items.length && "No more reviews"}
      {r.data?.items.length === 50 && (
        <button onClick={() => more(r.data!.items[49].id)}>More reviews</button>
      )}
    </>
  ) : (
    <Pending q={q} />
  );
}
