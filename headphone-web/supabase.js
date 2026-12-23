(function () {
  const cfg = window.HEADPHONE_CONFIG;
  const base = cfg.SUPABASE_URL.replace(/\/+$/, "");

  function headers(extra) {
    return Object.assign(
      {
        apikey: cfg.SUPABASE_ANON_KEY,
        Authorization: "Bearer " + cfg.SUPABASE_ANON_KEY,
        Accept: "application/json",
        "Content-Type": "application/json"
      },
      extra || {}
    );
  }

  async function rest(path, options) {
    const opts = options || {};
    const init = {
      method: opts.method || "GET",
      headers: headers(opts.headers)
    };
    if (opts.body !== undefined) init.body = JSON.stringify(opts.body);
    if (opts.prefer) init.headers.Prefer = opts.prefer;
    const res = await fetch(base + "/rest/v1/" + path, init);
    const text = await res.text();
    if (!res.ok) throw new Error("Supabase error " + res.status + ": " + text.slice(0, 200));
    if (!text) return null;
    try {
      return JSON.parse(text);
    } catch (_) {
      return null;
    }
  }

  window.HeadPhoneAPI = {
    base: base,
    async fetchApprovedReleases() {
      return (
        (await rest(
          "releases?status=eq.approved&select=*,tracks(*),users(*)&order=created_at.desc"
        )) || []
      );
    },
    async fetchAllUsers() {
      return (await rest("users?select=*&order=created_at.asc")) || [];
    },
    async incrementPlayCount(trackId) {
      try {
        await rest("rpc/increment_play_count", { method: "POST", body: { track_id: trackId } });
      } catch (_) {
        /* play never fails because a counter did */
      }
    }
  };
})();
