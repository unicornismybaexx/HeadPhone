(function () {
  const cfg = (window.PC_APP && window.PC_APP.config) || {
    SUPABASE_URL: "https://gyyozdqnruwgwuzvijni.supabase.co",
    SUPABASE_ANON_KEY: "sb_publishable_KYo6Pd3Yi8MDURgWX6PVwA_PcZbE_XT"
  };
  const base = String(cfg.SUPABASE_URL || "").replace(/\/+$/, "");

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
    const init = { method: opts.method || "GET", headers: headers(opts.headers) };
    if (opts.body !== undefined) init.body = JSON.stringify(opts.body);
    if (opts.prefer) init.headers.Prefer = opts.prefer;
    const res = await fetch(base + "/rest/v1/" + path, init);
    const text = await res.text();
    if (!res.ok) throw new Error("Supabase error " + res.status + ": " + text.slice(0, 240));
    if (!text) return null;
    try {
      return JSON.parse(text);
    } catch (_) {
      return null;
    }
  }

  async function sha256(value) {
    const data = new TextEncoder().encode(value);
    const digest = await crypto.subtle.digest("SHA-256", data);
    return Array.from(new Uint8Array(digest))
      .map(function (b) {
        return b.toString(16).padStart(2, "0");
      })
      .join("");
  }

  function enc(value) {
    return encodeURIComponent(value);
  }

  window.HeadPhoneAPI = {
    base: base,
    async fetchApprovedReleases() {
      return (await rest("releases?status=eq.approved&select=*,tracks(*),users(*)&order=created_at.desc")) || [];
    },
    async fetchPendingReleases() {
      return (await rest("releases?status=eq.pending&select=*,tracks(*),users(*)&order=created_at.desc")) || [];
    },
    async fetchAllReleases() {
      return (await rest("releases?select=*,tracks(*),users(*)&order=created_at.desc")) || [];
    },
    async fetchAllUsers() {
      return (await rest("users?select=*&order=created_at.asc")) || [];
    },
    async incrementPlayCount(trackId) {
      try {
        await rest("rpc/increment_play_count", { method: "POST", body: { track_id: trackId } });
      } catch (_) {}
    },
    async approveRelease(releaseId) {
      return rest("releases?id=eq." + enc(releaseId), {
        method: "PATCH",
        prefer: "return=minimal",
        body: { status: "approved", admin_note: null }
      });
    },
    async rejectRelease(releaseId, note) {
      return rest("releases?id=eq." + enc(releaseId), {
        method: "PATCH",
        prefer: "return=minimal",
        body: { status: "rejected", admin_note: note }
      });
    },
    async setVerified(userId, verified) {
      return rest("users?id=eq." + enc(userId), {
        method: "PATCH",
        prefer: "return=minimal",
        body: { verified: !!verified }
      });
    }
  };

  function guessMime(name) {
    const ext = (name.split(".").pop() || "").toLowerCase();
    const map = {
      png: "image/png",
      webp: "image/webp",
      gif: "image/gif",
      jpg: "image/jpeg",
      jpeg: "image/jpeg",
      mp3: "audio/mpeg",
      wav: "audio/wav",
      flac: "audio/flac",
      m4a: "audio/mp4",
      mp4: "video/mp4",
      webm: "video/webm",
      mov: "video/quicktime"
    };
    return map[ext] || "application/octet-stream";
  }

  function extensionFor(file) {
    const mime = file.type || guessMime(file.name);
    if (mime.includes("png")) return "png";
    if (mime.includes("webp")) return "webp";
    if (mime.includes("gif")) return "gif";
    if (mime.includes("jpeg") || mime.includes("jpg")) return "jpg";
    if (mime.includes("mpeg") || mime.includes("mp3")) return "mp3";
    if (mime.includes("wav")) return "wav";
    if (mime.includes("flac")) return "flac";
    if (mime.includes("quicktime")) return "mov";
    if (mime.includes("webm")) return "webm";
    if (mime.includes("mp4") && mime.startsWith("audio")) return "m4a";
    if (mime.includes("mp4")) return "mp4";
    const ext = (file.name.split(".").pop() || "bin").toLowerCase();
    return ext || "bin";
  }

  function artistFromRow(row) {
    return {
      id: row.id,
      username: row.username,
      role: row.role || "artist",
      artistName: row.artist_name || "",
      displayName: row.artist_name || row.username,
      bio: row.bio || "",
      avatarUrl: row.avatar_url || "",
      bannerUrl: row.banner_url || "",
      logoUrl: row.logo_url || "",
      verified: !!row.verified
    };
  }

  window.CvntAPI = {
    base: base,
    artistFromRow: artistFromRow,
    extensionFor: extensionFor,
    async signUp(username, password, artistName) {
      const existing = await rest("users?username=eq." + enc(username) + "&select=id");
      if (existing && existing.length) throw new Error("Username already taken");
      const rows = await rest("users", {
        method: "POST",
        prefer: "return=representation",
        body: {
          username: username,
          password_hash: await sha256(password),
          role: "artist",
          artist_name: artistName
        }
      });
      return artistFromRow(rows[0]);
    },
    async signIn(username, password) {
      const rows = await rest("users?username=eq." + enc(username) + "&select=*");
      if (!rows || !rows.length) throw new Error("No account with that username");
      if (rows[0].password_hash !== (await sha256(password))) throw new Error("Wrong password");
      return artistFromRow(rows[0]);
    },
    async fetchUser(userId) {
      const rows = await rest("users?id=eq." + enc(userId) + "&select=*");
      return rows && rows.length ? artistFromRow(rows[0]) : null;
    },
    async updateUser(userId, fields) {
      const rows = await rest("users?id=eq." + enc(userId), {
        method: "PATCH",
        prefer: "return=representation",
        body: fields
      });
      return rows && rows.length ? artistFromRow(rows[0]) : null;
    },
    async fetchArtistReleases(artistId) {
      const rows = await rest("releases?artist_id=eq." + enc(artistId) + "&select=*,tracks(*)&order=created_at.desc");
      return (rows || []).map(function (r) {
        const tracks = (r.tracks || []).slice().sort(function (a, b) {
          return (a.track_number || 0) - (b.track_number || 0);
        });
        return {
          id: r.id,
          title: r.title,
          releaseType: r.release_type || "Single",
          coverUrl: r.cover_url,
          animatedCoverUrl: r.animated_cover_url,
          genre: r.genre,
          releaseDate: r.release_date,
          status: r.status || "pending",
          adminNote: r.admin_note,
          tracks: tracks
        };
      });
    },
    async upload(bucket, path, file) {
      const contentType = file.type && file.type !== "application/octet-stream" ? file.type : guessMime(file.name);
      const res = await fetch(base + "/storage/v1/object/" + bucket + "/" + path, {
        method: "POST",
        headers: {
          apikey: cfg.SUPABASE_ANON_KEY,
          Authorization: "Bearer " + cfg.SUPABASE_ANON_KEY,
          "Content-Type": contentType,
          "x-upsert": "true",
          "cache-control": "3600"
        },
        body: file
      });
      const text = await res.text();
      if (!res.ok) throw new Error("Upload to " + bucket + " failed (" + res.status + "): " + text.slice(0, 200));
      return base + "/storage/v1/object/public/" + bucket + "/" + path;
    },
    async createRelease(artistId, meta, tracks, audioUrls) {
      const body = {
        artist_id: artistId,
        title: meta.title,
        release_type: meta.releaseType,
        genre: meta.genre,
        release_date: meta.releaseDate,
        status: "pending"
      };
      if (meta.coverUrl) body.cover_url = meta.coverUrl;
      if (meta.animatedCoverUrl) body.animated_cover_url = meta.animatedCoverUrl;
      const rows = await rest("releases", { method: "POST", prefer: "return=representation", body: body });
      const releaseId = rows[0].id;
      const trackRows = tracks.map(function (t, index) {
        return {
          release_id: releaseId,
          artist_id: artistId,
          track_number: index + 1,
          title: t.title,
          audio_url: audioUrls[index],
          duration_ms: t.durationMs || 0,
          explicit: !!t.explicit,
          play_count: 0
        };
      });
      if (trackRows.length) {
        await rest("tracks", { method: "POST", prefer: "return=minimal", body: trackRows });
      }
      return releaseId;
    }
  };
})();
