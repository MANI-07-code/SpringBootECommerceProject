import { Link, useLocation, useNavigate } from "react-router-dom";
import { useForm } from "react-hook-form";
import { useQueryClient } from "@tanstack/react-query";
import { z } from "zod";
import { api, current } from "../api/client";
import { useAction, useShop, has } from "../shared";
import type { Values } from "../types";
export const forms = {
  signin: ["Sign in", "username", "password"],
  signup: ["Create account", "username", "email", "password"],
  "forgot-password": ["Request reset code", "email"],
  "reset-password": ["Reset password", "token", "password"],
  "request-verification": ["Request verification code", "email"],
  "verify-email": ["Verify email", "token"],
};
export function Auth({ mode }: { mode: keyof typeof forms }) {
  const [title, ...fields] = forms[mode],
    {
      register,
      handleSubmit,
      formState: { errors },
    } = useForm<Values>();
  const { busy, run } = useAction(),
    nav = useNavigate(),
    loc = useLocation(),
    qc = useQueryClient(),
    { notice } = useShop();
  async function save(v: Values) {
    await api("/auth/" + mode, "POST", v);
    if (mode === "signin") {
      const user = await current();
      if (!user) throw Error("Session unavailable. Allow cookies and retry.");
      qc.removeQueries({ predicate: (q) => q.queryKey[0] !== "session" });
      qc.setQueryData(["session"], user);
      nav(
        loc.state?.from ??
          (has(user, "ADMIN")
            ? "/admin"
            : has(user, "SELLER")
              ? "/seller"
              : "/"),
        { replace: true },
      );
      return;
    }
    if (mode === "reset-password") {
      qc.removeQueries({ predicate: (q) => q.queryKey[0] !== "session" });
      qc.setQueryData(["session"], null);
    }
    notice(
      fields.includes("email") && mode !== "signup"
        ? "If your account exists, check your email."
        : "Success. You can continue.",
    );
    nav(
      mode === "forgot-password"
        ? "/reset-password"
        : mode === "request-verification"
          ? "/verify-email"
          : mode === "verify-email"
            ? "/account"
            : "/signin",
      { state: loc.state },
    );
  }
  return (
    <section className="panel narrow">
      <small>FORMA ACCOUNT</small>
      <h1>{title}</h1>
      <form
        className="fields"
        onSubmit={handleSubmit((v) => run(() => save(v)))}
      >
        {fields.map((k) => (
          <label key={k}>
            {k === "token" ? "One-time code" : k[0].toUpperCase() + k.slice(1)}
            <input
              type={
                k === "password" ? "password" : k === "email" ? "email" : "text"
              }
              autoComplete={
                k === "password"
                  ? mode === "signin"
                    ? "current-password"
                    : "new-password"
                  : k === "token"
                    ? "one-time-code"
                    : k
              }
              {...register(k, {
                required: "Required",
                validate: (x) => {
                  if (k === "email")
                    return (
                      z.email().max(30).safeParse(x).success ||
                      "Enter a valid email up to 30 characters"
                    );
                  if (k === "username")
                    return (
                      (x.trim().length > 0 && x.length <= 20) ||
                      "Enter up to 20 characters"
                    );
                  if (k === "token")
                    return x.length === 43 || "Enter the 43-character code";
                  const min = mode === "reset-password" ? 12 : 6;
                  return (
                    mode === "signin" ||
                    (x.length >= min &&
                      x.length <= 40 &&
                      new TextEncoder().encode(x).length <= 72) ||
                    "Use " + min + "–40 characters, up to 72 bytes"
                  );
                },
              })}
            />
            <span role="alert">{errors[k]?.message}</span>
          </label>
        ))}
        <button disabled={busy}>{title}</button>
      </form>
      {mode === "signin" ? (
        <div className="row">
          <Link to="/signup" state={loc.state}>
            Create account
          </Link>
          <Link to="/forgot-password">Forgot password?</Link>
        </div>
      ) : (
        <Link to="/signin">Back to sign in</Link>
      )}
      {mode === "forgot-password" && (
        <Link to="/reset-password">I have a reset code</Link>
      )}
    </section>
  );
}
