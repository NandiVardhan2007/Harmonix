import { spawnSync } from "node:child_process";
import { existsSync } from "node:fs";
import { join } from "node:path";
import { fileURLToPath } from "node:url";

const cwd = fileURLToPath(new URL(".", import.meta.url));
const windows = process.platform === "win32";
const command = process.argv[2];
const env = { ...process.env };

function run(program, args, capture = false) {
  const result = spawnSync(program, args, {
    cwd, env, encoding: "utf8", stdio: capture ? ["ignore", "pipe", "inherit"] : "inherit",
  });
  if (result.error) console.error(result.error.message);
  if (result.status !== 0) process.exit(result.status ?? 1);
  return result.stdout?.trim();
}

const targetOS = process.argv[3]?.split("/")[0] || (windows ? "windows" : process.platform);
if (command === "build" && !["windows", "linux"].includes(targetOS)) {
  throw new Error("Harmonix Desktop supports Windows and Linux builds.");
}
run("go", ["version"]);
if (windows) {
  const bash = join(env.ProgramFiles || "C:/Program Files", "Git/bin/bash.exe");
  run(existsSync(bash) ? bash : "bash", ["scripts/dux-go-modfile.sh"]);
  env.GOFLAGS = [env.GOFLAGS, "-modfile=.mygo/dux-go/go.mod"].filter(Boolean).join(" ");
}

if (command === "test") {
  run("go", ["test", "./..."]);
} else if (command === "build") {
  const target = process.argv[3];
  run("go", ["tool", "mygo", "build", ...(target ? ["-platform", target] : [])]);
} else if (command === "run") {
  run("go", ["run", ".", ...process.argv.slice(3)]);
} else {
  throw new Error("Expected run, build or test");
}
