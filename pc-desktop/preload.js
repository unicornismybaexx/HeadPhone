const { contextBridge } = require("electron");
const fs = require("fs");
const path = require("path");

let mode = "headphone";
let config = null;

(process.argv || []).forEach((arg) => {
  if (arg.indexOf("--pc-mode=") === 0) mode = arg.substring("--pc-mode=".length);
  if (arg.indexOf("--pc-config=") === 0) {
    try {
      config = JSON.parse(Buffer.from(arg.substring("--pc-config=".length), "base64").toString("utf8"));
    } catch (_) {}
  }
});

if (!config) {
  try {
    config = JSON.parse(fs.readFileSync(path.join(__dirname, "config", "supabase.json"), "utf8"));
  } catch (_) {
    config = { SUPABASE_URL: "", SUPABASE_ANON_KEY: "" };
  }
}

contextBridge.exposeInMainWorld("PC_APP", { mode: mode, config: config });
