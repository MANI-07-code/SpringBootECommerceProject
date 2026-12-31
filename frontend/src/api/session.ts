import type { QueryClient } from "@tanstack/react-query";
import type { User } from "../types";

// Replace identity-bound state as one operation. Never broadcast credentials.
export function setSession(
  client: QueryClient,
  user: User | null,
  notify = true,
) {
  void client.cancelQueries({ queryKey: ["session"] });
  client.removeQueries({ predicate: (q) => q.queryKey[0] !== "session" });
  client.setQueryData(["session"], user);
  if (notify)
    localStorage.setItem("forma:identity-change", crypto.randomUUID());
}
export function listenForSession(client: QueryClient) {
  function sync(event: StorageEvent) {
    if (event.key !== "forma:identity-change") return;
    setSession(client, null, false);
    void client.invalidateQueries({ queryKey: ["session"] });
  }
  window.addEventListener("storage", sync);
  return () => window.removeEventListener("storage", sync);
}
