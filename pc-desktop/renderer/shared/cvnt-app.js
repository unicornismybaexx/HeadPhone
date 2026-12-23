(function () {
  const pc = window.PC_APP || { mode: "headphone" };
  if (pc.mode !== "cvnt") {
    const other = document.getElementById("cvnt-root");
    if (other) other.remove();
    return;
  }
  const hpRoot = document.getElementById("headphone-root");
  if (hpRoot) hpRoot.remove();
  const audioEl = document.getElementById("audio");
  if (audioEl) audioEl.remove();

  const api = window.CvntAPI;
  const app = document.getElementById("cvnt-root");
  const SESSION_KEY = "cvnt_pc_session";

  const state = {
    user: loadSession(),
    screen: loadSession() ? "dashboard" : "auth",
    authMode: 0,
    releases: [],
    loading: false,
    error: null,
    flash: null,
    busy: false,
    profile: null,
    release: null
  };

  function esc(v) {
    return String(v == null ? "" : v)
      .replace(/&/g, "&amp;")
      .replace(/</g, "&lt;")
      .replace(/>/g, "&gt;")
      .replace(/"/g, "&quot;")
      .replace(/'/g, "&#39;");
  }

  function loadSession() {
    try {
      const raw = localStorage.getItem(SESSION_KEY);
      return raw ? JSON.parse(raw) : null;
    } catch (_) {
      return null;
    }
  }

  function saveSession(user) {
    state.user = user;
    try {
      if (user) localStorage.setItem(SESSION_KEY, JSON.stringify(user));
      else localStorage.removeItem(SESSION_KEY);
    } catch (_) {}
  }

  function today() {
    const d = new Date();
    return d.getFullYear() + "-" + String(d.getMonth() + 1).padStart(2, "0") + "-" + String(d.getDate()).padStart(2, "0");
  }

  function fmtDuration(ms) {
    if (!ms || ms <= 0) return "--:--";
    const s = Math.floor(ms / 1000);
    return Math.floor(s / 60) + ":" + String(s % 60).padStart(2, "0");
  }

  function readDuration(file) {
    return new Promise(function (resolve) {
      try {
        const url = URL.createObjectURL(file);
        const el = new Audio();
        const done = function (value) {
          URL.revokeObjectURL(url);
          resolve(value);
        };
        el.preload = "metadata";
        el.onloadedmetadata = function () {
          done(isFinite(el.duration) ? Math.round(el.duration * 1000) : 0);
        };
        el.onerror = function () {
          done(0);
        };
        el.src = url;
      } catch (_) {
        resolve(0);
      }
    });
  }

  function statusLabel(status) {
    if (status === "approved") return "Approved & Live on HeadPhone";
    if (status === "rejected") return "Rejected";
    return "Pending Review";
  }

  function authView() {
    const signUp = state.authMode === 1;
    return (
      '<div class="auth-wrap"><div class="panel auth-card">' +
      '<p style="margin:0;color:var(--cyan);font-size:10px;letter-spacing:1.8px;font-weight:700">ARTIST DISTRIBUTION STUDIO</p>' +
      '<h1 style="margin:4px 0 2px;font-size:34px">CVNT</h1>' +
      '<p style="margin:0 0 16px">Username + password only. No email required.</p>' +
      '<div class="segment"><button data-auth-mode="0" class="' + (!signUp ? "active" : "") + '">Sign In</button><button data-auth-mode="1" class="' + (signUp ? "active" : "") + '">Sign Up</button></div>' +
      (signUp ? '<label class="field"><span>Artist display name</span><input class="field" id="authArtist" type="text" placeholder="e.g. CVNT Artist" /></label>' : "") +
      '<label class="field"><span>Username</span><input class="field" id="authUser" type="text" placeholder="Username" autocapitalize="off" /></label>' +
      '<label class="field"><span>Password</span><input class="field" id="authPass" type="password" placeholder="Password" /></label>' +
      (state.error ? '<p class="error">' + esc(state.error) + "</p>" : "") +
      '<button class="btn primary" id="authSubmit" style="width:100%;margin-top:14px"' + (state.busy ? " disabled" : "") + ">" + (state.busy ? "Please wait…" : signUp ? "Create Artist Account" : "Sign In to CVNT") + "</button>" +
      '<p style="margin-top:12px">Your music goes live on HeadPhone after CVNT approves the release.</p>' +
      "</div></div>"
    );
  }

  function sidebar() {
    const item = function (key, label) {
      return '<button class="nav-btn ' + (state.screen === key ? "active" : "") + '" data-nav="' + key + '">' + label + "</button>";
    };
    return (
      '<aside class="sidebar">' +
      '<div class="brand"><h1>CVNT</h1><p>Artist Distribution Studio</p></div>' +
      item("dashboard", "📊 Dashboard") +
      item("profile", "🎨 Artist Profile Studio") +
      item("release", "➕ New Release") +
      '<div class="sidebar-footer">Uploads keep PNG, WebP and GIF transparency intact. Releases go live after CVNT approval.</div>' +
      "</aside>"
    );
  }

  function dashboardView() {
    const u = state.user;
    const totalStreams = state.releases.reduce(function (sum, r) {
      return sum + r.tracks.reduce(function (s, t) { return s + (t.play_count || 0); }, 0);
    }, 0);
    const live = state.releases.filter(function (r) { return r.status === "approved"; }).length;
    let html =
      '<div class="row" style="margin-bottom:8px">' +
      (u.avatarUrl ? '<img class="login-art" src="' + esc(u.avatarUrl) + '" alt="" />' : '<div class="login-art"></div>') +
      '<div class="grow"><h1 class="page-title" style="font-size:26px">' + esc(u.artistName || u.username) + (u.verified ? " ✓" : "") + '</h1><p class="page-sub" style="margin:0">' + esc(u.username) + "</p></div>" +
      '<button class="btn small" id="refreshBtn">Refresh</button>' +
      '<button class="btn small" id="newReleaseBtn">+ New Release</button>' +
      '<button class="btn small" id="signOutBtn">Sign out</button>' +
      "</div>" +
      '<div class="stats">' +
      '<div class="stat"><b>' + totalStreams + "</b><span>Total Streams</span></div>" +
      '<div class="stat"><b>' + state.releases.length + "</b><span>Releases</span></div>" +
      '<div class="stat"><b>' + live + "</b><span>Live on HeadPhone</span></div>" +
      "</div>";
    if (state.flash) html += '<p class="notice">' + esc(state.flash) + "</p>";
    if (state.error) html += '<p class="error">' + esc(state.error) + "</p>";
    if (state.loading) html += '<div class="panel"><p>Loading your releases…</p></div>';
    if (!state.loading && !state.releases.length) {
      html += '<div class="panel"><h3>No releases yet</h3><p>Tap + New Release to submit your first Single, EP or Album to CVNT.</p></div>';
    }
    state.releases.forEach(function (r) {
      const plays = r.tracks.reduce(function (s, t) { return s + (t.play_count || 0); }, 0);
      html +=
        '<div class="panel"><div class="admin-release">' +
        '<div class="art-col">' + (r.coverUrl ? '<img class="cover" src="' + esc(r.coverUrl) + '" alt="" />' : '<div class="cover-ph"></div>') + "</div>" +
        '<div class="grow"><div class="row"><div class="grow"><h3>' + esc(r.title) + '</h3><p>' + esc([r.releaseType, r.genre, r.releaseDate].filter(Boolean).join(" · ")) + '</p><span class="badge ' + esc(r.status) + '">' + esc(statusLabel(r.status)) + "</span></div>" +
        '<span class="muted" style="color:#22d3ee">' + r.tracks.length + " track" + (r.tracks.length === 1 ? "" : "s") + " · " + plays + " streams</span></div>" +
        (r.adminNote ? '<p style="color:' + (r.status === "rejected" ? "#ffb0b0" : "") + '">CVNT note: ' + esc(r.adminNote) + "</p>" : "") +
        '<div class="track-list" style="margin-top:8px">' +
        r.tracks
          .map(function (t) {
            return '<div class="track-row" style="cursor:default"><div class="info"><div class="t">' + esc(t.track_number + ". " + t.title) + (t.explicit ? '<span class="explicit">E</span>' : "") + '</div></div><div class="meta">' + esc(fmtDuration(t.duration_ms) + " · " + (t.play_count || 0) + " plays") + "</div></div>";
          })
          .join("") +
        "</div></div></div></div>";
    });
    return html;
  }

  function defaultProfile() {
    const u = state.user;
    return {
      displayName: u.artistName || "",
      bio: u.bio || "",
      avatarFile: null,
      bannerFile: null,
      logoFile: null,
      avatarPreview: u.avatarUrl || "",
      bannerPreview: u.bannerUrl || "",
      logoPreview: u.logoUrl || ""
    };
  }

  function pickerHtml(label, hint, id, accept, preview, checker, wide) {
    return (
      '<div class="picker">' +
      '<label class="preview ' + (checker ? "checker " : "") + (wide ? "wide" : "") + '">' +
      '<input id="' + id + '" type="file" accept="' + accept + '" />' +
      (preview ? '<img src="' + esc(preview) + '" alt="" />' : "<span>Empty</span>") +
      "</label>" +
      '<div class="grow"><h3>' + esc(label) + '</h3><p class="sub">' + esc(hint) + "</p></div>" +
      "</div>"
    );
  }

  function profileView() {
    if (!state.profile) state.profile = defaultProfile();
    const p = state.profile;
    return (
      '<h1 class="page-title">Artist Profile Studio</h1><p class="page-sub">Customize your Avatar, Banner and Large Transparent Artist Logo.</p>' +
      '<div class="panel">' +
      '<label class="field"><span>Artist display name</span><input class="field" id="pfName" type="text" value="' + esc(p.displayName) + '" /></label>' +
      '<label class="field"><span>Bio</span><textarea class="field" id="pfBio">' + esc(p.bio) + "</textarea></label>" +
      "</div>" +
      '<div class="panel">' +
      pickerHtml("Profile Avatar", "Square portrait shown on your artist page.", "pfAvatar", "image/*", p.avatarPreview, false, false) +
      pickerHtml("Artist Banner", "Wide header image for your HeadPhone artist page.", "pfBanner", "image/*", p.bannerPreview, false, true) +
      pickerHtml("Large Transparent Artist Logo", "PNG, transparent WebP or transparent GIF. Raw bytes are uploaded without re-encoding.", "pfLogo", "image/png,image/webp,image/gif,image/*", p.logoPreview, true, true) +
      "</div>" +
      (state.error ? '<p class="error">' + esc(state.error) + "</p>" : "") +
      '<button class="btn primary" id="saveProfileBtn"' + (state.busy ? " disabled" : "") + ">" + (state.busy ? "Saving…" : "Save Profile") + "</button>"
    );
  }

  function defaultRelease() {
    return {
      releaseType: "Single",
      title: "",
      genre: "",
      releaseDate: today(),
      coverFile: null,
      coverPreview: "",
      animatedFile: null,
      animatedPreview: "",
      tracks: []
    };
  }

  function releaseView() {
    if (!state.release) state.release = defaultRelease();
    const r = state.release;
    return (
      '<h1 class="page-title">New Release</h1><p class="page-sub">Choose Single, EP or Album, add cover art and audio from your PC, then submit to CVNT.</p>' +
      '<div class="panel">' +
      '<label class="field"><span>Release type</span></label>' +
      '<div class="type-row">' +
      ["Single", "EP", "Album"]
        .map(function (t) {
          return '<button class="btn' + (r.releaseType === t ? " active" : "") + '" data-release-type="' + t + '">' + t + "</button>";
        })
        .join("") +
      "</div>" +
      '<label class="field"><span>Release title</span><input class="field" id="relTitle" type="text" value="' + esc(r.title) + '" placeholder="Release title" /></label>' +
      '<label class="field"><span>Genre</span><input class="field" id="relGenre" type="text" value="' + esc(r.genre) + '" placeholder="Genre" /></label>' +
      '<label class="field"><span>Release date</span><input class="field" id="relDate" type="date" value="' + esc(r.releaseDate) + '" /></label>' +
      "</div>" +
      '<div class="panel">' +
      pickerHtml("Square Cover Art", "Required. Square JPG/PNG/WebP artwork.", "relCover", "image/*", r.coverPreview, false, false) +
      pickerHtml("Animated Cover (optional)", "GIF, animated WebP or looping muted MP4/WebM.", "relAnimated", "image/gif,image/webp,image/*,video/mp4,video/webm", r.animatedPreview, false, true) +
      "</div>" +
      '<div class="panel">' +
      '<div class="row"><h3 class="grow">Tracks</h3><input id="relAudio" type="file" accept="audio/*" multiple style="display:none" /><button class="btn small" id="addAudioBtn">+ Add Audio Files</button></div>' +
      '<p>MP3, WAV, FLAC or M4A. Files upload as-is to Supabase Storage.</p>' +
      (r.tracks.length === 0 ? '<p>No tracks added yet.</p>' : "") +
      r.tracks
        .map(function (t, index) {
          return (
            '<div class="track-edit">' +
            '<div class="row"><span class="num">' + (index + 1) + '</span><span class="grow muted">' + esc(fmtDuration(t.durationMs)) + "</span>" +
            '<label class="todo"><input type="checkbox" data-explicit="' + index + '"' + (t.explicit ? " checked" : "") + " /> Explicit</label>" +
            '<button class="btn small red" data-remove-track="' + index + '">Remove</button></div>' +
            '<input class="field" type="text" data-track-title="' + index + '" value="' + esc(t.title) + '" placeholder="Track ' + (index + 1) + ' title" />' +
            "</div>"
          );
        })
        .join("") +
      "</div>" +
      (state.error ? '<p class="error">' + esc(state.error) + "</p>" : "") +
      '<button class="btn primary" id="submitReleaseBtn"' + (state.busy ? " disabled" : "") + ">" + (state.busy ? "Uploading to CVNT…" : "Submit to CVNT") + "</button>"
    );
  }

  function render() {
    if (state.screen === "auth" || !state.user) {
      app.innerHTML = authView();
    } else {
      let content = dashboardView();
      if (state.screen === "profile") content = profileView();
      else if (state.screen === "release") content = releaseView();
      app.innerHTML = '<div class="layout">' + sidebar() + '<main class="main"><div class="content">' + content + "</div></main></div>";
      app.querySelectorAll("[data-nav]").forEach(function (btn) {
        btn.addEventListener("click", function () {
          const key = btn.getAttribute("data-nav");
          state.screen = key;
          state.error = null;
          if (key === "profile" && !state.profile) state.profile = defaultProfile();
          if (key === "release" && !state.release) state.release = defaultRelease();
          render();
          if (key === "dashboard") loadDashboard();
        });
      });
    }
    bind();
  }

  function bind() {
    const on = function (id, event, handler) {
      const el = document.getElementById(id);
      if (el) el.addEventListener(event, handler);
    };
    const all = function (sel, event, handler) {
      app.querySelectorAll(sel).forEach(function (el) {
        el.addEventListener(event, function (e) {
          handler(el, e);
        });
      });
    };

    if (state.screen === "auth") {
      all("[data-auth-mode]", "click", function (btn) {
        state.authMode = Number(btn.getAttribute("data-auth-mode"));
        state.error = null;
        render();
      });
      on("authSubmit", "click", async function () {
        const username = (document.getElementById("authUser").value || "").trim();
        const password = document.getElementById("authPass").value || "";
        const artistEl = document.getElementById("authArtist");
        const artistName = artistEl ? artistEl.value.trim() : "";
        if (!username || !password) return fail("Enter a username and password");
        if (state.authMode === 1 && !artistName) return fail("Enter your artist display name");
        state.busy = true;
        state.error = null;
        render();
        try {
          const artist = state.authMode === 1 ? await api.signUp(username, password, artistName) : await api.signIn(username, password);
          saveSession(artist);
          state.busy = false;
          state.screen = "dashboard";
          state.flash = null;
          render();
          loadDashboard();
        } catch (e) {
          fail(e.message || "Could not sign in");
        }
      });
      return;
    }

    if (state.screen === "dashboard") {
      on("refreshBtn", "click", function () { loadDashboard(); });
      on("newReleaseBtn", "click", function () {
        state.release = defaultRelease();
        state.screen = "release";
        state.error = null;
        render();
      });
      on("signOutBtn", "click", function () {
        saveSession(null);
        state.screen = "auth";
        state.releases = [];
        state.profile = null;
        state.release = null;
        state.flash = null;
        state.error = null;
        render();
      });
      return;
    }

    if (state.screen === "profile") {
      const p = state.profile;
      on("pfName", "input", function (e) { p.displayName = e.target.value; });
      on("pfBio", "input", function (e) { p.bio = e.target.value; });
      const bindFile = function (id, key) {
        on(id, "change", function (e) {
          const file = e.target.files && e.target.files[0];
          if (!file) return;
          p[key + "File"] = file;
          if (p[key + "Preview"] && p[key + "Preview"].indexOf("blob:") === 0) URL.revokeObjectURL(p[key + "Preview"]);
          p[key + "Preview"] = URL.createObjectURL(file);
          render();
        });
      };
      bindFile("pfAvatar", "avatar");
      bindFile("pfBanner", "banner");
      bindFile("pfLogo", "logo");
      on("saveProfileBtn", "click", async function () {
        state.busy = true;
        state.error = null;
        render();
        try {
          const stamp = Date.now();
          const fields = { artist_name: p.displayName.trim(), bio: p.bio.trim() };
          if (p.avatarFile) fields.avatar_url = await api.upload("avatars", state.user.id + "/avatar_" + stamp + "." + api.extensionFor(p.avatarFile), p.avatarFile);
          if (p.bannerFile) fields.banner_url = await api.upload("banners", state.user.id + "/banner_" + stamp + "." + api.extensionFor(p.bannerFile), p.bannerFile);
          if (p.logoFile) fields.logo_url = await api.upload("logos", state.user.id + "/logo_" + stamp + "." + api.extensionFor(p.logoFile), p.logoFile);
          const updated = await api.updateUser(state.user.id, fields);
          if (updated) saveSession(updated);
          state.busy = false;
          state.profile = null;
          state.screen = "dashboard";
          state.flash = "Profile saved.";
          render();
        } catch (e) {
          fail(e.message || "Could not save your profile");
        }
      });
      return;
    }

    if (state.screen === "release") {
      const r = state.release;
      all("[data-release-type]", "click", function (btn) {
        r.releaseType = btn.getAttribute("data-release-type");
        render();
      });
      on("relTitle", "input", function (e) { r.title = e.target.value; });
      on("relGenre", "input", function (e) { r.genre = e.target.value; });
      on("relDate", "input", function (e) { r.releaseDate = e.target.value; });
      on("relCover", "change", function (e) {
        const file = e.target.files && e.target.files[0];
        if (!file) return;
        r.coverFile = file;
        if (r.coverPreview && r.coverPreview.indexOf("blob:") === 0) URL.revokeObjectURL(r.coverPreview);
        r.coverPreview = URL.createObjectURL(file);
        render();
      });
      on("relAnimated", "change", function (e) {
        const file = e.target.files && e.target.files[0];
        if (!file) return;
        r.animatedFile = file;
        if (r.animatedPreview && r.animatedPreview.indexOf("blob:") === 0) URL.revokeObjectURL(r.animatedPreview);
        r.animatedPreview = URL.createObjectURL(file);
        render();
      });
      on("addAudioBtn", "click", function () {
        const input = document.getElementById("relAudio");
        if (input) input.click();
      });
      on("relAudio", "change", async function (e) {
        const files = Array.from(e.target.files || []);
        for (let i = 0; i < files.length; i++) {
          const file = files[i];
          const durationMs = await readDuration(file);
          r.tracks.push({
            file: file,
            title: (file.name || "Untitled track").replace(/\.[^.]+$/, "") || "Untitled track",
            durationMs: durationMs,
            explicit: false
          });
        }
        render();
      });
      all("[data-track-title]", "input", function (input) {
        const idx = Number(input.getAttribute("data-track-title"));
        if (r.tracks[idx]) r.tracks[idx].title = input.value;
      });
      all("[data-explicit]", "change", function (check) {
        const idx = Number(check.getAttribute("data-explicit"));
        if (r.tracks[idx]) r.tracks[idx].explicit = check.checked;
      });
      all("[data-remove-track]", "click", function (btn) {
        r.tracks.splice(Number(btn.getAttribute("data-remove-track")), 1);
        render();
      });
      on("submitReleaseBtn", "click", async function () {
        if (!r.title.trim()) return fail("Enter a release title");
        if (!r.coverFile) return fail("Pick square cover art");
        if (!r.tracks.length) return fail("Add at least one audio track");
        state.busy = true;
        state.error = null;
        render();
        try {
          const stamp = Date.now();
          const safeType = r.releaseType.replace(/\s+/g, "_");
          const coverUrl = await api.upload("covers", state.user.id + "/cover_" + stamp + "_" + safeType + "." + api.extensionFor(r.coverFile), r.coverFile);
          let animatedUrl = null;
          if (r.animatedFile) animatedUrl = await api.upload("covers", state.user.id + "/animated_" + stamp + "." + api.extensionFor(r.animatedFile), r.animatedFile);
          const audioUrls = [];
          for (let i = 0; i < r.tracks.length; i++) {
            const t = r.tracks[i];
            audioUrls.push(await api.upload("audio", state.user.id + "/audio_" + stamp + "_" + (i + 1) + "." + api.extensionFor(t.file), t.file));
          }
          await api.createRelease(
            state.user.id,
            {
              title: r.title.trim(),
              releaseType: r.releaseType,
              genre: r.genre.trim(),
              releaseDate: r.releaseDate,
              coverUrl: coverUrl,
              animatedCoverUrl: animatedUrl
            },
            r.tracks,
            audioUrls
          );
          state.busy = false;
          state.release = defaultRelease();
          state.screen = "dashboard";
          state.flash = "Release submitted to CVNT for review.";
          render();
          loadDashboard();
        } catch (e) {
          fail(e.message || "Could not submit the release");
        }
      });
    }
  }

  function fail(message) {
    state.error = message;
    state.busy = false;
    render();
  }

  async function loadDashboard() {
    if (!state.user) return;
    state.loading = true;
    state.error = null;
    if (state.screen === "dashboard") render();
    try {
      const results = await Promise.all([api.fetchArtistReleases(state.user.id), api.fetchUser(state.user.id)]);
      state.releases = results[0] || [];
      if (results[1]) saveSession(results[1]);
    } catch (e) {
      state.error = e.message || "Could not load your dashboard";
    } finally {
      state.loading = false;
      if (state.screen === "dashboard") render();
    }
  }

  render();
  if (state.user) loadDashboard();
})();
