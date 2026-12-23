(function () {
  const pc = window.PC_APP || { mode: "headphone" };
  if (pc.mode === "cvnt") {
    const other = document.getElementById("cvnt-root");
    if (other) other.remove();
    return;
  }
  const cvntRoot = document.getElementById("cvnt-root");
  if (cvntRoot) cvntRoot.remove();

  const api = window.HeadPhoneAPI;
  const app = document.getElementById("headphone-root");
  const audio = document.getElementById("audio");
  const isAdmin = pc.mode === "admin";

  const state = {
    tab: "home",
    releases: [],
    artists: [],
    recentIds: loadRecent(),
    current: null,
    queue: [],
    query: "",
    artistId: null,
    adminPending: [],
    adminUsers: [],
    notes: {},
    loading: true,
    error: null,
    modalOpen: false
  };

  function esc(v) {
    return String(v == null ? "" : v)
      .replace(/&/g, "&amp;")
      .replace(/</g, "&lt;")
      .replace(/>/g, "&gt;")
      .replace(/"/g, "&quot;")
      .replace(/'/g, "&#39;");
  }

  function loadRecent() {
    try {
      return JSON.parse(localStorage.getItem("headphone_pc_recent") || "[]");
    } catch (_) {
      return [];
    }
  }

  function saveRecent(ids) {
    try {
      localStorage.setItem("headphone_pc_recent", JSON.stringify(ids.slice(0, 20)));
    } catch (_) {}
  }

  function fmt(ms) {
    if (!ms || ms <= 0) return "";
    const s = Math.floor(ms / 1000);
    return Math.floor(s / 60) + ":" + String(s % 60).padStart(2, "0");
  }

  function fmtCount(n) {
    if (n >= 1000000) return (n / 1000000).toFixed(1) + "M";
    if (n >= 1000) return (n / 1000).toFixed(1) + "K";
    return String(n || 0);
  }

  function isVideo(url) {
    return /\.(mp4|webm|mov|m4v)(\?.*)?$/i.test(url || "");
  }

  function coverImg(url, cls) {
    return url ? '<img class="' + cls + '" src="' + esc(url) + '" alt="" />' : '<div class="' + cls + ' cover-ph"></div>';
  }

  function animatedHtml(animatedUrl, coverUrl, cls) {
    if (animatedUrl && isVideo(animatedUrl)) {
      return '<video class="' + cls + '" src="' + esc(animatedUrl) + '" autoplay loop muted playsinline></video>';
    }
    return coverImg(animatedUrl || coverUrl, cls);
  }

  function normalizeReleases(rows) {
    return (rows || []).map(function (r) {
      const u = r.users || null;
      const artist = u
        ? {
            id: u.id,
            username: u.username,
            displayName: u.artist_name || u.username,
            role: u.role,
            bio: u.bio,
            avatarUrl: u.avatar_url,
            bannerUrl: u.banner_url,
            logoUrl: u.logo_url,
            verified: !!u.verified
          }
        : null;
      const tracks = (r.tracks || [])
        .slice()
        .sort(function (a, b) {
          return (a.track_number || 0) - (b.track_number || 0);
        })
        .map(function (t) {
          return {
            id: t.id,
            releaseId: r.id,
            trackNumber: t.track_number || 1,
            title: t.title,
            audioUrl: t.audio_url,
            durationMs: t.duration_ms || 0,
            explicit: !!t.explicit,
            playCount: t.play_count || 0,
            releaseTitle: r.title,
            coverUrl: r.cover_url,
            animatedCoverUrl: r.animated_cover_url,
            artistName: artist ? artist.displayName : "CVNT Artist"
          };
        });
      return {
        id: r.id,
        artistId: r.artist_id,
        title: r.title,
        releaseType: r.release_type || "Single",
        coverUrl: r.cover_url,
        animatedCoverUrl: r.animated_cover_url,
        genre: r.genre,
        releaseDate: r.release_date,
        status: r.status,
        adminNote: r.admin_note,
        createdAt: r.created_at,
        artist: artist,
        tracks: tracks
      };
    });
  }

  function buildShell() {
    app.innerHTML =
      '<div class="layout">' +
      '<aside class="sidebar">' +
      '<div class="brand"><h1>HeadPhone</h1><p>' + (isAdmin ? "Admin · Powered by CVNT" : "Powered by CVNT") + "</p></div>" +
      '<button class="nav-btn active" data-tab="home">🏠 Home</button>' +
      '<button class="nav-btn" data-tab="search">🔍 Search</button>' +
      '<button class="nav-btn" data-tab="library">🎵 Library</button>' +
      (isAdmin ? '<button class="nav-btn cvnt" data-tab="admin">🛡 CVNT Approvals</button>' : "") +
      '<div class="sidebar-footer">Streaming only CVNT-approved releases.</div>' +
      "</aside>" +
      '<main class="main"><div id="content" class="content"></div></main>' +
      "</div>" +
      '<footer id="playerbar" class="playerbar" hidden></footer>' +
      '<div id="npModal"></div>';

    app.querySelectorAll(".nav-btn").forEach(function (btn) {
      btn.addEventListener("click", function () {
        const tab = btn.getAttribute("data-tab");
        state.tab = tab;
        state.artistId = null;
        if (tab === "admin") loadAdmin();
        renderContent();
      });
    });

    const range = function () {
      const r = document.getElementById("npRange");
      if (r) {
        audio.currentTime = (r.value / 1000) * (audio.duration || 0);
      }
    };
    audio.addEventListener("play", function () {
      renderPlayer();
      syncModalPlay();
    });
    audio.addEventListener("pause", function () {
      renderPlayer();
      syncModalPlay();
    });
    audio.addEventListener("timeupdate", updateTimes);
    audio.addEventListener("loadedmetadata", updateTimes);
    audio.addEventListener("ended", nextTrack);
    window.addEventListener("keydown", function (e) {
      if (e.code === "Space" && state.current && e.target.tagName !== "INPUT" && e.target.tagName !== "TEXTAREA") {
        e.preventDefault();
        togglePlay();
      }
    });
    void range;
  }

  async function loadCatalog() {
    state.loading = true;
    state.error = null;
    renderContent();
    try {
      const rows = await api.fetchApprovedReleases();
      state.releases = normalizeReleases(rows);
      const map = {};
      state.releases.forEach(function (r) {
        if (r.artist && !map[r.artist.id]) map[r.artist.id] = r.artist;
      });
      state.artists = Object.keys(map)
        .map(function (k) {
          return map[k];
        })
        .sort(function (a, b) {
          return Number(b.verified) - Number(a.verified);
        });
    } catch (e) {
      state.error = e.message || "Could not load HeadPhone";
    } finally {
      state.loading = false;
      renderContent();
    }
  }

  async function loadAdmin() {
    state.loading = true;
    state.error = null;
    renderContent();
    try {
      const rows = await api.fetchPendingReleases();
      state.adminPending = normalizeReleases(rows);
      state.adminUsers = await api.fetchAllUsers();
    } catch (e) {
      state.error = e.message || "Could not load the CVNT approval queue";
    } finally {
      state.loading = false;
      if (state.tab === "admin") renderContent();
    }
  }

  function allTracks() {
    return state.releases.reduce(function (acc, r) {
      return acc.concat(r.tracks);
    }, []);
  }

  function findRelease(track) {
    return (
      state.releases.find(function (r) {
        return r.id === track.releaseId;
      }) || null
    );
  }

  function playTrack(track, release) {
    state.current = { track: track, release: release || null };
    state.queue = release && release.tracks && release.tracks.length ? release.tracks : [track];
    audio.src = track.audioUrl;
    audio.play().catch(function () {});
    api.incrementPlayCount(track.id);
    state.recentIds = [track.id].concat(state.recentIds.filter(function (id) { return id !== track.id; })).slice(0, 20);
    saveRecent(state.recentIds);
    renderPlayer();
    if (state.modalOpen) renderModal();
    if (document.getElementById("content")) renderContent();
  }

  function togglePlay() {
    if (!state.current) return;
    if (audio.paused) audio.play().catch(function () {});
    else audio.pause();
  }

  function nextTrack() {
    if (!state.current) return;
    const idx = state.queue.findIndex(function (t) { return t.id === state.current.track.id; });
    if (idx >= 0 && idx < state.queue.length - 1) playTrack(state.queue[idx + 1], state.current.release);
  }

  function prevTrack() {
    if (!state.current) return;
    if (audio.currentTime > 3.5) {
      audio.currentTime = 0;
      return;
    }
    const idx = state.queue.findIndex(function (t) { return t.id === state.current.track.id; });
    if (idx > 0) playTrack(state.queue[idx - 1], state.current.release);
    else audio.currentTime = 0;
  }

  function releaseCard(r) {
    return (
      '<div class="release-card" data-release="' + esc(r.id) + '">' +
      '<div class="art">' + coverImg(r.coverUrl, "cover") + (r.animatedCoverUrl ? '<span class="live-tag">LIVE COVER</span>' : "") + "</div>" +
      '<div class="title">' + esc(r.title) + "</div>" +
      '<div class="sub">' + esc(r.releaseType + " · " + (r.artist ? r.artist.displayName : "CVNT Artist")) + "</div>" +
      "</div>"
    );
  }

  function artistCard(a) {
    return (
      '<div class="artist-card" data-artist="' + esc(a.id) + '">' +
      (a.avatarUrl ? '<img class="avatar" src="' + esc(a.avatarUrl) + '" alt="" />' : '<div class="avatar-ph">' + esc((a.displayName || "A").slice(0, 1).toUpperCase()) + "</div>") +
      '<div class="name">' + esc(a.displayName) + (a.verified ? ' <span class="verified">✓</span>' : "") + "</div>" +
      "</div>"
    );
  }

  function trackRow(t, trailing) {
    return (
      '<div class="track-row" data-track="' + esc(t.id) + '">' +
      coverImg(t.coverUrl, "cover") +
      '<div class="info"><div class="t">' + esc(t.title) + (t.explicit ? '<span class="explicit">E</span>' : "") + "</div>" +
      '<div class="s">' + esc((t.artistName || "CVNT Artist") + (t.releaseTitle ? " · " + t.releaseTitle : "")) + "</div></div>" +
      '<div class="meta">' + esc(trailing || fmt(t.durationMs)) + "</div>" +
      "</div>"
    );
  }

  function viewHome() {
    if (state.loading && !state.releases.length) return '<p class="muted">Loading HeadPhone…</p>';
    let html = '<h1 class="page-title">Home</h1><p class="page-sub">New music approved by CVNT.</p>';
    if (state.error) html += '<div class="panel"><p class="error">' + esc(state.error) + '</p><button class="btn small" data-action="retry">Retry</button></div>';
    if (!state.releases.length && !state.error) html += '<div class="panel"><p>No approved releases yet. CVNT is reviewing new music.</p></div>';
    if (state.releases.length) {
      html += '<h2 class="section">New Releases</h2><div class="grid">' + state.releases.map(releaseCard).join("") + "</div>";
    }
    if (state.artists.length) {
      html += '<h2 class="section">Featured Artists</h2><div class="artists-row">' + state.artists.map(artistCard).join("") + "</div>";
    }
    const tracks = allTracks();
    const recent = state.recentIds
      .map(function (id) { return tracks.find(function (t) { return t.id === id; }); })
      .filter(Boolean);
    if (recent.length) {
      html += '<h2 class="section">Recently Played</h2><div class="track-list">' + recent.slice(0, 8).map(function (t) { return trackRow(t); }).join("") + "</div>";
    }
    const top = tracks.slice().sort(function (a, b) { return (b.playCount || 0) - (a.playCount || 0); }).slice(0, 10);
    if (top.length) {
      html += '<h2 class="section">Top Tracks</h2><div class="track-list">' + top.map(function (t) { return trackRow(t, fmtCount(t.playCount) + " plays"); }).join("") + "</div>";
    }
    return html;
  }

  function viewSearch() {
    const q = state.query.trim().toLowerCase();
    let html = '<h1 class="page-title">Search</h1><p class="page-sub">Across every CVNT-approved track, release and artist.</p>' +
      '<input id="searchInput" class="search-box" type="search" placeholder="Artists, albums, tracks" value="' + esc(state.query) + '" />';
    if (!q) return html;
    const artists = state.artists.filter(function (a) {
      return a.displayName.toLowerCase().includes(q) || a.username.toLowerCase().includes(q);
    });
    const releases = state.releases.filter(function (r) {
      return r.title.toLowerCase().includes(q) || (r.genre || "").toLowerCase().includes(q) || (r.artist && r.artist.displayName.toLowerCase().includes(q)) || r.tracks.some(function (t) { return t.title.toLowerCase().includes(q); });
    });
    const tracks = allTracks().filter(function (t) { return t.title.toLowerCase().includes(q); });
    if (!artists.length && !releases.length && !tracks.length) {
      return html + '<div class="panel"><p>No results for "' + esc(state.query) + '"</p></div>';
    }
    if (artists.length) html += '<h2 class="section">Artists</h2><div class="artists-row">' + artists.map(artistCard).join("") + "</div>";
    if (releases.length) html += '<h2 class="section">Releases</h2><div class="grid">' + releases.map(releaseCard).join("") + "</div>";
    if (tracks.length) html += '<h2 class="section">Tracks</h2><div class="track-list">' + tracks.slice(0, 40).map(function (t) { return trackRow(t); }).join("") + "</div>";
    return html;
  }

  function viewLibrary() {
    let html = '<h1 class="page-title">Library</h1><p class="page-sub">Your HeadPhone collection.</p>';
    const tracks = allTracks();
    const recent = state.recentIds.map(function (id) { return tracks.find(function (t) { return t.id === id; }); }).filter(Boolean);
    if (recent.length) html += '<h2 class="section">Recently Played</h2><div class="track-list">' + recent.map(function (t) { return trackRow(t); }).join("") + "</div>";
    if (state.artists.length) {
      html += '<h2 class="section">Artists</h2><div class="artists-row">' + state.artists.map(artistCard).join("") + "</div>";
    }
    if (state.releases.length) {
      html += '<h2 class="section">All Approved Releases</h2><div class="grid">' + state.releases.map(releaseCard).join("") + "</div>";
    }
    if (!recent.length && !state.releases.length) html += '<div class="panel"><p>Your library is empty.</p></div>';
    return html;
  }

  function viewArtist() {
    const artist = state.artists.find(function (a) { return a.id === state.artistId; });
    if (!artist) return '<div class="panel"><p>Artist not found.</p></div>';
    const releases = state.releases.filter(function (r) { return r.artistId === artist.id; });
    let html = '<div class="artist-hero">' +
      (artist.bannerUrl ? '<img class="banner" src="' + esc(artist.bannerUrl) + '" alt="" />' : "") +
      '<button class="btn small back" data-action="back">‹ Back</button></div>' +
      '<div class="artist-head">' +
      (artist.avatarUrl ? '<img class="avatar" src="' + esc(artist.avatarUrl) + '" alt="" />' : '<div class="avatar-ph">' + esc(artist.displayName.slice(0, 1).toUpperCase()) + "</div>") +
      "<h2>" + esc(artist.displayName) + (artist.verified ? ' <span class="verified">✓</span>' : "") + "</h2>" +
      (artist.bio ? "<p>" + esc(artist.bio) + "</p>" : "") +
      (artist.logoUrl ? '<div class="logo-box"><img class="artist-logo" src="' + esc(artist.logoUrl) + '" alt="logo" /></div>' : "") +
      "</div>";
    if (!releases.length) html += '<div class="panel"><p>No approved releases yet.</p></div>';
    releases.forEach(function (r) {
      html += '<div class="panel"><div class="row"><div class="grow"><h3>' + esc(r.title) + '</h3><p>' + esc([r.releaseType, r.genre, r.releaseDate].filter(Boolean).join(" · ")) + "</p></div></div>" +
        '<div class="track-list">' + r.tracks.map(function (t) { return trackRow(t); }).join("") + "</div></div>";
    });
    return html;
  }

  function viewAdmin() {
    let html = '<h1 class="page-title">CVNT Approvals</h1><p class="page-sub">Review pending submissions, verify artists, and publish to HeadPhone.</p>';
    html += '<div class="row" style="margin-bottom:10px"><span class="grow muted">' + state.adminPending.length + ' pending release' + (state.adminPending.length === 1 ? "" : "s") + '</span><button class="btn small" data-action="admin-refresh">Refresh</button></div>';
    if (state.error) html += '<div class="panel"><p class="error">' + esc(state.error) + "</p></div>";
    if (state.loading && !state.adminPending.length) return html + '<div class="panel"><p>Loading approval queue…</p></div>';
    if (!state.adminPending.length) html += '<div class="panel"><p>No pending releases. The queue is clear.</p></div>';
    state.adminPending.forEach(function (r) {
      const a = r.artist;
      html += '<div class="panel">' +
        '<div class="admin-release">' +
        '<div class="art-col">' + coverImg(r.coverUrl, "cover") +
        (r.animatedCoverUrl ? (isVideo(r.animatedCoverUrl)
          ? '<video class="admin-preview" src="' + esc(r.animatedCoverUrl) + '" autoplay loop muted playsinline></video>'
          : '<img class="admin-preview" src="' + esc(r.animatedCoverUrl) + '" alt="animated cover" />') : "") +
        "</div>" +
        '<div class="grow">' +
        '<div class="row"><div class="grow"><h3>' + esc(r.title) + '</h3><p>' + esc([r.releaseType, r.genre, r.releaseDate].filter(Boolean).join(" · ")) + '</p><span class="badge ' + esc(r.status) + '">Pending Review</span></div>' +
        '<button class="btn small" data-action="toggle-verified" data-user="' + esc(a ? a.id : "") + '" data-verified="' + (a && a.verified ? "1" : "0") + '">' + (a && a.verified ? "✓ Verified Artist" : "Verify Artist") + "</button></div>" +
        '<div class="row" style="margin-top:10px">' +
        (a && a.avatarUrl ? '<img class="login-art" src="' + esc(a.avatarUrl) + '" alt="" />' : "") +
        '<div class="grow"><b>' + esc(a ? a.displayName : "Unknown Artist") + '</b> <span class="muted">@' + esc(a ? a.username : "artist") + "</span>" + (a && a.verified ? ' <span class="verified">✓</span>' : "") + "</div></div>" +
        (a && a.bannerUrl ? '<img class="admin-preview" src="' + esc(a.bannerUrl) + '" alt="banner" />' : "") +
        (a && a.logoUrl ? '<div class="row" style="margin-top:8px"><img class="admin-preview logo" style="width:150px;height:90px" src="' + esc(a.logoUrl) + '" alt="artist logo" /></div>' : "") +
        '<div class="track-list" style="margin-top:8px">' + r.tracks.map(function (t) { return trackRow(t); }).join("") + "</div>" +
        '<div class="row wrap" style="margin-top:10px">' +
        '<button class="btn green" data-action="approve" data-release="' + esc(r.id) + '">Approve & Publish to HeadPhone</button>' +
        '<input class="field grow" data-note="' + esc(r.id) + '" placeholder="Rejection note (optional)" value="' + esc(state.notes[r.id] || "") + '" style="min-width:200px" />' +
        '<button class="btn red" data-action="reject" data-release="' + esc(r.id) + '">Reject with Note</button>' +
        "</div></div></div></div>";
    });
    const users = state.adminUsers.filter(function (u) { return u.role !== "cvnt_admin"; });
    html += '<h2 class="section">Artist Verification</h2><div class="panel">';
    if (!users.length) html += '<p>No artists yet.</p>';
    users.forEach(function (u) {
      html += '<div class="row" style="padding:6px 0"><div class="grow"><b>' + esc(u.artist_name || u.username) + '</b> <span class="muted">@' + esc(u.username) + "</span>" + (u.verified ? ' <span class="verified">✓</span>' : "") + "</div>" +
        '<button class="btn small" data-action="toggle-verified" data-user="' + esc(u.id) + '" data-verified="' + (u.verified ? "1" : "0") + '">' + (u.verified ? "Verified ✓" : "Verify") + "</button></div>";
    });
    html += "</div>";
    return html;
  }

  function renderContent() {
    const content = document.getElementById("content");
    if (!content) return;
    content.classList.toggle("with-player", !!state.current);
    if (state.tab === "admin" && !state.artistId) content.innerHTML = viewAdmin();
    else if (state.artistId) content.innerHTML = viewArtist();
    else if (state.tab === "search") content.innerHTML = viewSearch();
    else if (state.tab === "library") content.innerHTML = viewLibrary();
    else content.innerHTML = viewHome();

    app.querySelectorAll(".nav-btn").forEach(function (btn) {
      btn.classList.toggle("active", !state.artistId && btn.getAttribute("data-tab") === state.tab);
    });

    content.querySelectorAll("[data-artist]").forEach(function (el) {
      el.addEventListener("click", function () {
        state.artistId = el.getAttribute("data-artist");
        renderContent();
      });
    });
    content.querySelectorAll("[data-release]").forEach(function (el) {
      if (el.classList.contains("panel") || el.classList.contains("admin-release")) return;
      const id = el.getAttribute("data-release");
      const r = state.releases.find(function (x) { return x.id === id; });
      if (!r) return;
      el.addEventListener("click", function () {
        if (r.tracks.length) playTrack(r.tracks[0], r);
        else if (r.artist) {
          state.artistId = r.artist.id;
          renderContent();
        }
      });
    });
    content.querySelectorAll("[data-track]").forEach(function (el) {
      if (el.closest("[data-action]") && el.parentElement.closest("[data-action]")) return;
      el.addEventListener("click", function () {
        const id = el.getAttribute("data-track");
        let track = allTracks().find(function (t) { return t.id === id; });
        let release = track ? findRelease(track) : null;
        if (!track) {
          const pending = state.adminPending.find(function (p) { return p.tracks.some(function (t) { return t.id === id; }); });
          if (pending) {
            release = pending;
            track = pending.tracks.find(function (t) { return t.id === id; });
          }
        }
        if (track) playTrack(track, release);
      });
    });
    content.querySelectorAll("[data-action]").forEach(function (el) {
      el.addEventListener("click", async function () {
        const action = el.getAttribute("data-action");
        if (action === "back") {
          state.artistId = null;
          renderContent();
        } else if (action === "retry") {
          loadCatalog();
        } else if (action === "admin-refresh") {
          loadAdmin();
        } else if (action === "toggle-verified") {
          const userId = el.getAttribute("data-user");
          if (!userId) return;
          await api.setVerified(userId, el.getAttribute("data-verified") !== "1");
          await loadAdmin();
          await loadCatalog();
        } else if (action === "approve") {
          const id = el.getAttribute("data-release");
          el.disabled = true;
          el.textContent = "Publishing…";
          try {
            await api.approveRelease(id);
            await loadAdmin();
            await loadCatalog();
          } catch (e) {
            state.error = e.message;
            renderContent();
          }
        } else if (action === "reject") {
          const id = el.getAttribute("data-release");
          el.disabled = true;
          try {
            await api.rejectRelease(id, state.notes[id] || "Rejected by CVNT");
            await loadAdmin();
            await loadCatalog();
          } catch (e) {
            state.error = e.message;
            renderContent();
          }
        }
      });
    });
    content.querySelectorAll("[data-note]").forEach(function (input) {
      input.addEventListener("input", function () {
        state.notes[input.getAttribute("data-note")] = input.value;
      });
    });
    const search = document.getElementById("searchInput");
    if (search) {
      search.addEventListener("input", function () {
        state.query = search.value;
        const pos = search.selectionStart;
        renderContent();
        const next = document.getElementById("searchInput");
        if (next) {
          next.focus();
          next.setSelectionRange(pos, pos);
        }
      });
    }
  }

  function renderPlayer() {
    const bar = document.getElementById("playerbar");
    if (!bar) return;
    const content = document.getElementById("content");
    if (content) content.classList.toggle("with-player", !!state.current);
    if (!state.current) {
      bar.hidden = true;
      bar.innerHTML = "";
      return;
    }
    const t = state.current.track;
    const r = state.current.release;
    bar.hidden = false;
    bar.innerHTML =
      '<div class="bar-art" id="barArt">' + animatedHtml(r ? r.animatedCoverUrl : null, r ? r.coverUrl : t.coverUrl, "") + "</div>" +
      '<div class="info" id="barInfo"><div class="t">' + esc(t.title) + (t.explicit ? ' <span class="explicit">E</span>' : "") + '</div><div class="s">' + esc(((r && r.artist) ? r.artist.displayName : t.artistName) || "CVNT Artist") + (r ? " · " + esc(r.title) : "") + "</div></div>" +
      '<div class="controls"><button id="barPrev">⏮</button><button class="play" id="barPlay">' + (audio.paused ? "▶" : "❚❚") + '</button><button id="barNext">⏭</button></div>' +
      '<div class="progress"><span id="posNow">0:00</span><input id="npRange" type="range" min="0" max="1000" value="0" /><span id="posDur">' + esc(fmt(t.durationMs)) + "</span></div>";
    const art = document.getElementById("barArt");
    if (art) art.addEventListener("click", openModal);
    const info = document.getElementById("barInfo");
    if (info) info.addEventListener("click", openModal);
    document.getElementById("barPlay").addEventListener("click", togglePlay);
    document.getElementById("barNext").addEventListener("click", nextTrack);
    document.getElementById("barPrev").addEventListener("click", prevTrack);
    document.getElementById("npRange").addEventListener("input", function (e) {
      if (audio.duration) audio.currentTime = (Number(e.target.value) / 1000) * audio.duration;
    });
    updateTimes();
  }

  function updateTimes() {
    if (!state.current) return;
    const dur = audio.duration && isFinite(audio.duration) ? audio.duration : 0;
    const pos = audio.currentTime || 0;
    const range = document.getElementById("npRange");
    if (range && document.activeElement !== range) range.value = dur ? String(Math.round((pos / dur) * 1000)) : "0";
    const p = document.getElementById("posNow");
    if (p) p.textContent = fmt(pos * 1000) || "0:00";
    const d = document.getElementById("posDur");
    if (d) d.textContent = fmt(dur * 1000) || fmt(state.current.track.durationMs);
    const mp = document.getElementById("npModalPos");
    if (mp) mp.textContent = fmt(pos * 1000) || "0:00";
    const mr = document.getElementById("npModalRange");
    if (mr && document.activeElement !== mr) mr.value = dur ? String(Math.round((pos / dur) * 1000)) : "0";
  }

  function syncModalPlay() {
    const btn = document.getElementById("npModalPlay");
    if (btn) btn.textContent = audio.paused ? "▶ Play" : "❚❚ Pause";
  }

  function openModal() {
    state.modalOpen = true;
    renderModal();
  }

  function closeModal() {
    state.modalOpen = false;
    const el = document.getElementById("npModal");
    if (el) el.innerHTML = "";
  }

  function renderModal() {
    const el = document.getElementById("npModal");
    if (!el) return;
    if (!state.modalOpen || !state.current) {
      el.innerHTML = "";
      return;
    }
    const t = state.current.track;
    const r = state.current.release;
    el.innerHTML =
      '<div class="modal-backdrop" id="npBackdrop"><div class="modal">' +
      '<div class="row" style="margin-bottom:14px"><span class="grow muted" style="letter-spacing:1.4px;font-size:11px;font-weight:700">NOW PLAYING</span><button class="btn small" id="npClose">✕</button></div>' +
      '<div class="np-grid">' +
      '<div class="np-art">' + animatedHtml(r ? r.animatedCoverUrl : null, r ? r.coverUrl : t.coverUrl, "") + "</div>" +
      "<div>" +
      '<h2 style="margin:0 0 4px;font-size:26px">' + esc(t.title) + (t.explicit ? '<span class="explicit">E</span>' : "") + "</h2>" +
      '<p class="muted" style="margin:0 0 14px">' + esc(((r && r.artist) ? r.artist.displayName : t.artistName) || "CVNT Artist") + (r ? " · " + esc(r.title) : "") + "</p>" +
      '<input id="npModalRange" type="range" min="0" max="1000" value="0" style="width:100%;accent-color:#fff" />' +
      '<div class="row" style="justify-content:space-between;font-size:11px;color:var(--muted)"><span id="npModalPos">0:00</span><span>' + esc(fmt(r ? t.durationMs : t.durationMs)) + "</span></div>" +
      '<div class="row" style="justify-content:center;gap:14px;margin-top:16px">' +
      '<button class="btn" id="npModalPrev">⏮</button>' +
      '<button class="btn primary" id="npModalPlay">' + (audio.paused ? "▶ Play" : "❚❚ Pause") + "</button>" +
      '<button class="btn" id="npModalNext">⏭</button>' +
      "</div>" +
      (r && r.animatedCoverUrl ? '<p class="muted" style="margin-top:16px;font-size:11px">Animated cover is playing on loop (muted).</p>' : "") +
      "</div></div></div></div>";
    document.getElementById("npClose").addEventListener("click", closeModal);
    document.getElementById("npBackdrop").addEventListener("click", function (e) {
      if (e.target.id === "npBackdrop") closeModal();
    });
    document.getElementById("npModalPlay").addEventListener("click", togglePlay);
    document.getElementById("npModalPrev").addEventListener("click", prevTrack);
    document.getElementById("npModalNext").addEventListener("click", nextTrack);
    document.getElementById("npModalRange").addEventListener("input", function (e) {
      if (audio.duration) audio.currentTime = (Number(e.target.value) / 1000) * audio.duration;
    });
    updateTimes();
  }

  buildShell();
  renderContent();
  renderPlayer();
  loadCatalog();
})();
