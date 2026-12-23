(function () {
  const api = window.CvntAPI;
  const app = document.getElementById("app");
  const SESSION_KEY = "cvnt_web_session";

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

  function esc(value) {
    return String(value == null ? "" : value)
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
    const m = String(d.getMonth() + 1).padStart(2, "0");
    const day = String(d.getDate()).padStart(2, "0");
    return d.getFullYear() + "-" + m + "-" + day;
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

  function setError(message) {
    state.error = message;
    state.busy = false;
    render();
  }

  function statusLabel(status) {
    if (status === "approved") return "Approved & Live on HeadPhone";
    if (status === "rejected") return "Rejected";
    return "Pending Review";
  }

  /* ----------------------------- AUTH ----------------------------- */
  function renderAuth() {
    const signUp = state.authMode === 1;
    return (
      '<div class="fade-in">' +
      '<p class="kicker">Artist distribution studio</p>' +
      "<h1>CVNT</h1>" +
      '<p class="sub">Username + password only. No email required.</p>' +
      '<div class="card">' +
      '<div class="segment">' +
      '<button data-auth-mode="0" class="' + (!signUp ? "active" : "") + '">Sign In</button>' +
      '<button data-auth-mode="1" class="' + (signUp ? "active" : "") + '">Sign Up</button>' +
      "</div>" +
      (signUp
        ? '<label class="field"><span>Artist display name</span><input id="authArtist" type="text" placeholder="e.g. CVNT Artist" autocomplete="nickname" /></label>'
        : "") +
      '<label class="field"><span>Username</span><input id="authUser" type="text" placeholder="Username" autocomplete="username" autocapitalize="none" /></label>' +
      '<label class="field"><span>Password</span><input id="authPass" type="password" placeholder="Password" autocomplete="current-password" /></label>' +
      (state.error ? '<p class="error">' + esc(state.error) + "</p>" : "") +
      '<button class="primary block" id="authSubmit"' + (state.busy ? " disabled" : "") + ">" +
      (state.busy ? "Please wait…" : signUp ? "Create Artist Account" : "Sign In to CVNT") +
      "</button>" +
      "</div>" +
      '<p class="sub" style="margin-top:14px">Your music goes live on HeadPhone after CVNT approves the release.</p>' +
      "</div>"
    );
  }

  /* --------------------------- DASHBOARD --------------------------- */
  function renderDashboard() {
    const u = state.user;
    const totalStreams = state.releases.reduce(function (sum, r) {
      return sum + r.tracks.reduce(function (s, t) { return s + (t.play_count || 0); }, 0);
    }, 0);
    const live = state.releases.filter(function (r) { return r.status === "approved"; }).length;

    let html =
      '<div class="fade-in">' +
      '<div class="row">' +
      (u.avatarUrl ? '<img class="avatar" src="' + esc(u.avatarUrl) + '" alt="" />' : '<div class="avatar"></div>') +
      '<div class="grow"><p class="kicker">CVNT Studio</p><h2>' + esc(u.artistName || u.username) + (u.verified ? " ✓" : "") + "</h2></div>" +
      '<div class="top-actions">' +
      '<button class="ghost small" id="refreshBtn">Refresh</button>' +
      '<button class="ghost small" id="profileBtn">Profile</button>' +
      '<button class="ghost small" id="signOutBtn">Sign out</button>' +
      "</div></div>" +
      '<div class="stats">' +
      '<div class="stat"><b>' + totalStreams + "</b><span>Total Streams</span></div>" +
      '<div class="stat"><b>' + state.releases.length + "</b><span>Releases</span></div>" +
      '<div class="stat"><b>' + live + "</b><span>Live on HeadPhone</span></div>" +
      "</div>" +
      '<div class="row" style="margin-top:14px">' +
      '<button class="ghost grow" id="profileBtn2">Artist Profile Studio</button>' +
      '<button class="primary grow" id="newReleaseBtn">+ New Release</button>' +
      "</div>";

    if (state.flash) html += '<p class="notice">' + esc(state.flash) + "</p>";
    if (state.error) html += '<p class="error">' + esc(state.error) + "</p>";

    if (state.loading) {
      html += '<div class="card"><p class="muted" style="margin:0">Loading your releases…</p></div>';
    } else if (!state.releases.length) {
      html += '<div class="card"><h3>No releases yet</h3><p class="sub">Tap + New Release to submit your first Single, EP or Album to CVNT.</p></div>';
    }

    state.releases.forEach(function (r) {
      const plays = r.tracks.reduce(function (s, t) { return s + (t.play_count || 0); }, 0);
      html +=
        '<div class="card">' +
        '<div class="release-head">' +
        (r.coverUrl ? '<img class="thumb" src="' + esc(r.coverUrl) + '" alt="" />' : '<div class="thumb"></div>') +
        '<div class="grow"><h3>' + esc(r.title) + "</h3>" +
        '<p class="sub">' + esc([r.releaseType, r.genre, r.releaseDate].filter(Boolean).join(" · ")) + "</p>" +
        '<span class="badge ' + esc(r.status) + '">' + esc(statusLabel(r.status)) + "</span></div>" +
        "</div>" +
        (r.adminNote ? '<p class="sub" style="color:' + (r.status === "rejected" ? "#ffb0b0" : "") + '">CVNT note: ' + esc(r.adminNote) + "</p>" : "") +
        '<p class="sub" style="margin-top:8px;color:#22d3ee">' + r.tracks.length + " track" + (r.tracks.length === 1 ? "" : "s") + " · " + plays + " streams</p>" +
        r.tracks
          .map(function (t) {
            return (
              '<div class="track-line"><b>' + esc(t.track_number + ". " + t.title) + (t.explicit ? " [E]" : "") + "</b>" +
              esc(fmtDuration(t.duration_ms) + " · " + (t.play_count || 0) + " plays") + "</div>"
            );
          })
          .join("") +
        "</div>";
    });

    html += "</div>";
    return html;
  }

  /* ---------------------------- PROFILE ---------------------------- */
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
    const hasImage = preview || "";
    return (
      '<div class="picker">' +
      '<label class="preview ' + (checker ? "checker " : "") + (wide ? "wide" : "") + '">' +
      '<input id="' + id + '" type="file" accept="' + accept + '" />' +
      (hasImage ? '<img src="' + esc(preview) + '" alt="" />' : "<span>Empty</span>") +
      "</label>" +
      '<div class="grow"><h3>' + esc(label) + '</h3><p class="sub">' + esc(hint) + "</p></div>" +
      "</div>"
    );
  }

  function renderProfile() {
    if (!state.profile) state.profile = defaultProfile();
    const p = state.profile;
    return (
      '<div class="fade-in">' +
      '<div class="row"><button class="ghost small" id="backBtn">‹ Back</button><div class="grow"><h2>Artist Profile Studio</h2></div></div>' +
      '<div class="card">' +
      '<label class="field"><span>Artist display name</span><input id="pfName" type="text" value="' + esc(p.displayName) + '" /></label>' +
      '<label class="field"><span>Bio</span><textarea id="pfBio">' + esc(p.bio) + "</textarea></label>" +
      "</div>" +
      '<div class="card">' +
      pickerHtml("Profile Avatar", "Square portrait shown on your artist page.", "pfAvatar", "image/*", p.avatarPreview, false, false) +
      pickerHtml("Artist Banner", "Wide header image for your HeadPhone artist page.", "pfBanner", "image/*", p.bannerPreview, false, true) +
      pickerHtml("Large Transparent Artist Logo", "PNG, transparent WebP or transparent GIF. Raw bytes are uploaded without re-encoding.", "pfLogo", "image/png,image/webp,image/gif,image/*", p.logoPreview, true, true) +
      "</div>" +
      (state.error ? '<p class="error">' + esc(state.error) + "</p>" : "") +
      '<button class="primary block" id="saveProfileBtn"' + (state.busy ? " disabled" : "") + ">" + (state.busy ? "Saving…" : "Save Profile") + "</button>" +
      "</div>"
    );
  }

  /* ------------------------- RELEASE WIZARD ------------------------- */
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
      audioFile: null,
      tracks: []
    };
  }

  function renderRelease() {
    if (!state.release) state.release = defaultRelease();
    const r = state.release;
    return (
      '<div class="fade-in">' +
      '<div class="row"><button class="ghost small" id="backBtn">‹ Back</button><div class="grow"><h2>New Release</h2><p class="sub">Submit to CVNT for review</p></div></div>' +
      '<div class="card">' +
      '<label class="field"><span>Release type</span></label>' +
      '<div class="type-row">' +
      ["Single", "EP", "Album"]
        .map(function (t) {
          return '<button data-release-type="' + t + '" class="' + (r.releaseType === t ? "active" : "") + '">' + t + "</button>";
        })
        .join("") +
      "</div>" +
      '<label class="field"><span>Release title</span><input id="relTitle" type="text" value="' + esc(r.title) + '" placeholder="Release title" /></label>' +
      '<label class="field"><span>Genre</span><input id="relGenre" type="text" value="' + esc(r.genre) + '" placeholder="Genre" /></label>' +
      '<label class="field"><span>Release date</span><input id="relDate" type="date" value="' + esc(r.releaseDate) + '" /></label>' +
      "</div>" +
      '<div class="card">' +
      pickerHtml("Square Cover Art", "Required. Square JPG/PNG/WebP artwork.", "relCover", "image/*", r.coverPreview, false, false) +
      pickerHtml("Animated Cover (optional)", "GIF, animated WebP or looping muted MP4/WebM.", "relAnimated", "image/gif,image/webp,image/*,video/mp4,video/webm", r.animatedPreview, false, true) +
      "</div>" +
      '<div class="card">' +
      '<div class="row"><h3 class="grow">Tracks</h3><label class="grow"><input id="relAudio" type="file" accept="audio/*" multiple style="display:none" /><button class="small ghost" id="addAudioBtn">+ Add Audio Files</button></label></div>' +
      '<p class="sub">MP3, WAV, FLAC or M4A. Files upload as-is to Supabase Storage.</p>' +
      (r.tracks.length === 0 ? '<p class="sub">No tracks added yet.</p>' : "") +
      r.tracks
        .map(function (t, index) {
          return (
            '<div class="track-edit">' +
            '<div class="row"><span class="num">' + (index + 1) + '</span><span class="grow sub">' + esc(fmtDuration(t.durationMs)) + "</span>" +
            '<label class="todo"><input type="checkbox" data-explicit="' + index + '"' + (t.explicit ? " checked" : "") + " /> Explicit</label>" +
            '<button class="small danger" data-remove-track="' + index + '">Remove</button></div>' +
            '<input type="text" data-track-title="' + index + '" value="' + esc(t.title) + '" placeholder="Track ' + (index + 1) + ' title" />' +
            "</div>"
          );
        })
        .join("") +
      "</div>" +
      (state.error ? '<p class="error">' + esc(state.error) + "</p>" : "") +
      '<button class="primary block" id="submitReleaseBtn"' + (state.busy ? " disabled" : "") + ">" + (state.busy ? "Uploading to CVNT…" : "Submit to CVNT") + "</button>" +
      "</div>"
    );
  }

  function render() {
    if (state.screen === "auth" || !state.user) {
      app.innerHTML = renderAuth();
    } else if (state.screen === "profile") {
      app.innerHTML = renderProfile();
    } else if (state.screen === "release") {
      app.innerHTML = renderRelease();
    } else {
      app.innerHTML = renderDashboard();
    }
    bind();
  }

  function bind() {
    const on = function (id, event, handler) {
      const el = document.getElementById(id);
      if (el) el.addEventListener(event, handler);
    };

    if (state.screen === "auth") {
      app.querySelectorAll("[data-auth-mode]").forEach(function (btn) {
        btn.addEventListener("click", function () {
          state.authMode = Number(btn.getAttribute("data-auth-mode"));
          state.error = null;
          render();
        });
      });
      on("authSubmit", "click", async function () {
        const username = (document.getElementById("authUser").value || "").trim();
        const password = document.getElementById("authPass").value || "";
        const artistName = signUpArtistName();
        if (!username || !password) return setError("Enter a username and password");
        if (state.authMode === 1 && !artistName) return setError("Enter your artist display name");
        state.busy = true;
        state.error = null;
        render();
        try {
          const artist =
            state.authMode === 1
              ? await api.signUp(username, password, artistName)
              : await api.signIn(username, password);
          saveSession(artist);
          state.busy = false;
          state.screen = "dashboard";
          state.flash = null;
          render();
          loadDashboard();
        } catch (e) {
          setError(e.message || "Could not sign in");
        }
      });
      return;
    }

    function signUpArtistName() {
      const el = document.getElementById("authArtist");
      return el ? el.value.trim() : "";
    }

    if (state.screen === "dashboard") {
      on("refreshBtn", "click", function () { loadDashboard(); });
      on("profileBtn", "click", function () { openProfile(); });
      on("profileBtn2", "click", function () { openProfile(); });
      on("newReleaseBtn", "click", function () {
        state.release = defaultRelease();
        state.error = null;
        state.screen = "release";
        render();
      });
      on("signOutBtn", "click", function () {
        saveSession(null);
        state.screen = "auth";
        state.releases = [];
        state.profile = null;
        state.release = null;
        state.error = null;
        state.flash = null;
        render();
      });
      return;
    }

    on("backBtn", "click", function () {
      state.screen = "dashboard";
      state.error = null;
      render();
    });

    if (state.screen === "profile") {
      const p = state.profile;
      on("pfName", "input", function (e) { p.displayName = e.target.value; });
      on("pfBio", "input", function (e) { p.bio = e.target.value; });
      function bindFile(id, key) {
        on(id, "change", function (e) {
          const file = e.target.files && e.target.files[0];
          if (!file) return;
          p[key + "File"] = file;
          if (p[key + "Preview"] && p[key + "Preview"].startsWith("blob:")) URL.revokeObjectURL(p[key + "Preview"]);
          p[key + "Preview"] = URL.createObjectURL(file);
          render();
        });
      }
      bindFile("pfAvatar", "avatar");
      bindFile("pfBanner", "banner");
      bindFile("pfLogo", "logo");
      on("saveProfileBtn", "click", async function () {
        state.busy = true;
        state.error = null;
        render();
        try {
          const stamp = Date.now();
          const fields = {
            artist_name: p.displayName.trim(),
            bio: p.bio.trim()
          };
          if (p.avatarFile) {
            fields.avatar_url = await api.upload("avatars", state.user.id + "/avatar_" + stamp + "." + api.extensionFor(p.avatarFile), p.avatarFile);
          }
          if (p.bannerFile) {
            fields.banner_url = await api.upload("banners", state.user.id + "/banner_" + stamp + "." + api.extensionFor(p.bannerFile), p.bannerFile);
          }
          if (p.logoFile) {
            fields.logo_url = await api.upload("logos", state.user.id + "/logo_" + stamp + "." + api.extensionFor(p.logoFile), p.logoFile);
          }
          const updated = await api.updateUser(state.user.id, fields);
          if (updated) saveSession(updated);
          state.busy = false;
          state.profile = null;
          state.screen = "dashboard";
          state.flash = "Profile saved.";
          render();
        } catch (e) {
          setError(e.message || "Could not save your profile");
        }
      });
      return;
    }

    if (state.screen === "release") {
      const r = state.release;
      app.querySelectorAll("[data-release-type]").forEach(function (btn) {
        btn.addEventListener("click", function () {
          r.releaseType = btn.getAttribute("data-release-type");
          render();
        });
      });
      on("relTitle", "input", function (e) { r.title = e.target.value; });
      on("relGenre", "input", function (e) { r.genre = e.target.value; });
      on("relDate", "input", function (e) { r.releaseDate = e.target.value; });
      on("relCover", "change", function (e) {
        const file = e.target.files && e.target.files[0];
        if (!file) return;
        r.coverFile = file;
        if (r.coverPreview && r.coverPreview.startsWith("blob:")) URL.revokeObjectURL(r.coverPreview);
        r.coverPreview = URL.createObjectURL(file);
        render();
      });
      on("relAnimated", "change", function (e) {
        const file = e.target.files && e.target.files[0];
        if (!file) return;
        r.animatedFile = file;
        if (r.animatedPreview && r.animatedPreview.startsWith("blob:")) URL.revokeObjectURL(r.animatedPreview);
        r.animatedPreview = URL.createObjectURL(file);
        render();
      });
      on("addAudioBtn", "click", function () {
        const input = document.getElementById("relAudio");
        if (input) input.click();
      });
      on("relAudio", "change", async function (e) {
        const files = Array.from(e.target.files || []);
        if (!files.length) return;
        for (const file of files) {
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
      app.querySelectorAll("[data-track-title]").forEach(function (input) {
        input.addEventListener("input", function () {
          const idx = Number(input.getAttribute("data-track-title"));
          if (r.tracks[idx]) r.tracks[idx].title = input.value;
        });
      });
      app.querySelectorAll("[data-explicit]").forEach(function (check) {
        check.addEventListener("change", function () {
          const idx = Number(check.getAttribute("data-explicit"));
          if (r.tracks[idx]) r.tracks[idx].explicit = check.checked;
        });
      });
      app.querySelectorAll("[data-remove-track]").forEach(function (btn) {
        btn.addEventListener("click", function () {
          r.tracks.splice(Number(btn.getAttribute("data-remove-track")), 1);
          render();
        });
      });
      on("submitReleaseBtn", "click", async function () {
        if (!r.title.trim()) return setError("Enter a release title");
        if (!r.coverFile) return setError("Pick square cover art");
        if (!r.tracks.length) return setError("Add at least one audio track");
        state.busy = true;
        state.error = null;
        render();
        try {
          const stamp = Date.now();
          const safeType = r.releaseType.replace(/\s+/g, "_");
          const coverUrl = await api.upload("covers", state.user.id + "/cover_" + stamp + "_" + safeType + "." + api.extensionFor(r.coverFile), r.coverFile);
          let animatedUrl = null;
          if (r.animatedFile) {
            animatedUrl = await api.upload("covers", state.user.id + "/animated_" + stamp + "." + api.extensionFor(r.animatedFile), r.animatedFile);
          }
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
          setError(e.message || "Could not submit the release");
        }
      });
    }
  }

  function openProfile() {
    state.profile = defaultProfile();
    state.error = null;
    state.screen = "profile";
    render();
  }

  async function loadDashboard() {
    if (!state.user) return;
    state.loading = true;
    state.error = null;
    if (state.screen === "dashboard") render();
    try {
      const results = await Promise.all([
        api.fetchArtistReleases(state.user.id),
        api.fetchUser(state.user.id)
      ]);
      state.releases = results[0] || [];
      if (results[1]) {
        saveSession(results[1]);
      }
    } catch (e) {
      state.error = e.message || "Could not load your dashboard";
    } finally {
      state.loading = false;
      if (state.screen === "dashboard") render();
    }
  }

  if ("serviceWorker" in navigator) {
    window.addEventListener("load", function () {
      navigator.serviceWorker.register("sw.js").catch(function () {});
    });
  }

  render();
  if (state.user) loadDashboard();
})();
