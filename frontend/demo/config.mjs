import { randomBytes } from "node:crypto";
import { execFileSync } from "node:child_process";
import { homedir } from "node:os";
import { join } from "node:path";
import { mkdirSync, writeFileSync } from "node:fs";
const dir = join(homedir(), ".codex", "forma-p5-local");
if (
  execFileSync("docker", ["volume", "ls", "-q", "--filter", "name=forma-p5"], {
    encoding: "utf8",
  }).trim()
)
  throw Error("Existing demo volumes. Reuse original configuration.");
mkdirSync(dir, { recursive: true, mode: 0o700 });
const passwords = ["ROOT", "RUNTIME", "TEST"].map(
  (k) => "SHOP_" + k + "_PASSWORD=" + randomBytes(16).toString("hex"),
);
writeFileSync(
  join(dir, "runtime.env"),
  [
    ...passwords,
    "JWT_SECRET=" + randomBytes(48).toString("base64"),
    "SHOP_TEST_PORT=13395",
    "SHOP_HTTP_PORT=18149",
    "SHOP_REDIS_PORT=16449",
    "SHOP_KAFKA_PORT=19149",
    "",
  ].join("\n"),
  { flag: "wx", mode: 0o600 },
);
