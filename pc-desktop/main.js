const { app, BrowserWindow, shell } = require("electron");
const path = require("path");
const fs = require("fs");

function resolveMode() {
  const args = process.argv || [];
  let mode = null;
  args.forEach((a) => {
    if (a.startsWith("--mode=")) mode = a.split("=")[1];
  });
  if (mode) return mode;
  const haystack = (app.getName() + " " + path.basename(process.execPath)).toLowerCase();
  if (haystack.includes("cvnt")) return "cvnt";
  if (haystack.includes("admin")) return "admin";
  return "headphone";
}

function loadConfig() {
  try {
    const raw = fs.readFileSync(path.join(__dirname, "config", "supabase.json"), "utf8");
    return JSON.parse(raw);
  } catch (_) {
    return {
      SUPABASE_URL: "https://gyyozdqnruwgwuzvijni.supabase.co",
      SUPABASE_ANON_KEY: "sb_publishable_KYo6Pd3Yi8MDURgWX6PVwA_PcZbE_XT"
    };
  }
}

const mode = resolveMode();
const config = loadConfig();
const titles = { headphone: "HeadPhone", admin: "HeadPhone Admin", cvnt: "CVNT" };

app.setName(titles[mode] || "HeadPhone");

app.whenReady().then(() => {
  const win = new BrowserWindow({
    width: 1360,
    height: 880,
    minWidth: 1000,
    minHeight: 680,
    backgroundColor: "#07070d",
    title: titles[mode] || "HeadPhone",
    autoHideMenuBar: true,
    webPreferences: {
      preload: path.join(__dirname, "preload.js"),
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: false,
      additionalArguments: [
        "--pc-mode=" + mode,
        "--pc-config=" + Buffer.from(JSON.stringify(config), "utf8").toString("base64")
      ]
    }
  });
  win.loadFile(path.join(__dirname, "renderer", "index.html"));
  win.webContents.setWindowOpenHandler(({ url }) => {
    shell.openExternal(url);
    return { action: "deny" };
  });
});

app.on("window-all-closed", () => {
  if (process.platform !== "darwin") app.quit();
});
