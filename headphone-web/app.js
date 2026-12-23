(function () {
  const api = window.HeadPhoneAPI;
  const audio = document.getElementById("audio");
  const view = document.getElementById("view");
  const mini = document.getElementById("mini");
  const tabbar = document.getElementById("tabbar");
  const nowPlaying = document.getElementById("nowPlaying");
  const sheet = document.getElementById("sheet");

  const state = {
    releases: [],
    artists: [],
    tab: "home",
    query: "",
    artistId: null,
    current: null,
    queue: [],
    recentIds: loadRecent(),
    loading: true,
    error: null
  };

  function esc(value) {
    return String(value == null ? "" : value)
      .replace(/&/g, "&amp;")
      .replace(/</g, "&lt;")
      .replace(/>/g, "&gt;")
      .replace(/"/g, "&quot;")
      .replace(/'/g, "&#39;");
  }

  function loadRecent() {
    try {
      return JSON.parse(localStorage.getItem("headphone_recent") || "[]");
    } catch (_) {
      return [];
    }
  }

  function saveRecent(ids) {
    try {
      localStorage.setItem("headphone_recent", JSON.stringify(ids.slice(0, 20)));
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
        createdAt: r.created_at,
        artist: artist,
        tracks: tracks
      };
    });
  }

  async function loadCatalog() {
    state.loading = true;
    state.error = null;
    render();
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
      state.error = e.message || "Could not load the HeadPhone catalog";
    } finally {
      state.loading = false;
      render();
    }
  }

  function allTracks() {
    return state.releases.reduce(function (acc, r) {
      return acc.concat(r.tracks);
    }, []);
  }

  function findReleaseForTrack(track) {
    return (
      state.releases.find(function (r) {
        return r.id === track.releaseId;
      }) || null
    );
  }

  function animatedCoverHtml(animatedUrl, coverUrl, cls) {
    const media = animatedUrl || coverUrl;
    if (animatedUrl && isVideo(animatedUrl)) {
      return '<video class="' + cls + '" src="' + esc(animatedUrl) + '" autoplay loop muted playsinline></video>';
    }
    if (media) {
      return '<img class="' + cls + '" src="' + esc(media) + '" alt="cover" />';
    }
    return '<div class="' + cls + ' cover-placeholder"></div>';
  }

  function coverImg(url, cls) {
    if (url) return '<img class="' + cls + '" src="' + esc(url) + '" alt="cover" loading="lazy" />';
    return "";
  }

  function stationCard(r) {
    return (
      '<div class="card" data-release="' + esc(r.id) + '">' +
      '<div class="art">' +
      coverImg(r.coverUrl, "cover") +
      (r.animatedCoverUrl ? '<span class="live-tag">LIVE COVER</span>' : "") +
      "</div>" +
      '<div class="title">' + esc(r.title) + "</div>" +
      '<div class="sub">' + esc(r.releaseType + " · " + (r.artist ? r.artist.displayName : "CVNT Artist")) + "</div>" +
      "</div>"
    );
  }

  function artistCard(a) {
    return (
      '<div class="artist-card" data-artist="' + esc(a.id) + '">' +
      (a.avatarUrl
        ? '<img class="avatar" src="' + esc(a.avatarUrl) + '" alt="" loading="lazy" />'
        : '<div class="avatar-placeholder">' + esc((a.displayName || "A").slice(0, 1).toUpperCase()) + "</div>") +
      '<div class="name">' + esc(a.displayName) + (a.verified ? ' <span class="verified">✓</span>' : "") + "</div>" +
      "</div>"
    );
  }

  function trackRow(t, trailing) {
    return (
      '<div class="track-row" data-track="' + esc(t.id) + '">' +
      coverImg(t.coverUrl, "cover") +
      '<div class="info">' +
      '<div class="t">' + esc(t.title) + (t.explicit ? '<span class="explicit">E</span>' : "") + "</div>" +
      '<div class="s">' + esc(t.artistName || "CVNT Artist") + (t.releaseTitle ? " · " + esc(t.releaseTitle) : "") + "</div>" +
      "</div>" +
      '<div class="meta">' + esc(trailing || fmt(t.durationMs)) + "</div>" +
      "</div>"
    );
  }

  function renderHome() {
    if (state.loading && !state.releases.length) return '<div class="hint">Loading HeadPhone…</div>';
    let html = "";
    if (state.error) {
      html += '<div class="panel"><p style="color:#ff9b9b;margin:0 0 8px">' + esc(state.error) + '</p><button class="tab active" id="retryBtn">Retry</button></div>';
    }
    if (!state.releases.length && !state.error) {
      html += '<div class="hint">No approved releases yet. CVNT is reviewing new music.</div>';
    }
    if (state.releases.length) {
      html += '<h2 class="section-title">New Releases</h2><div class="row">';
      html += state.releases.map(stationCard).join("");
      html += "</div>";
    }
    if (state.artists.length) {
      html += '<h2 class="section-title">Featured Artists</h2><div class="row">';
      html += state.artists.map(artistCard).join("");
      html += "</div>";
    }
    const tracks = allTracks();
    const recent = state.recentIds
      .map(function (id) {
        return tracks.find(function (t) {
          return t.id === id;
        });
      })
      .filter(Boolean);
    if (recent.length) {
      html += '<h2 class="section-title">Recently Played</h2>';
      html += recent.slice(0, 8).map(function (t) { return trackRow(t); }).join("");
    }
    const top = tracks
      .slice()
      .sort(function (a, b) {
        return (b.playCount || 0) - (a.playCount || 0);
      })
      .slice(0, 10);
    if (top.length) {
      html += '<h2 class="section-title">Top Tracks</h2>';
      html += top.map(function (t) { return trackRow(t, fmtCount(t.playCount) + " plays"); }).join("");
    }
    return html;
  }

  function renderSearch() {
    const q = state.query.trim().toLowerCase();
    let html = '<div class="search-wrap"><input id="searchInput" type="search" placeholder="Artists, albums, tracks" value="' + esc(state.query) + '" autocomplete="off" /></div>';
    if (!q) {
      html += '<div class="hint">Search every CVNT-approved artist, release and track.</div>';
      return html;
    }
    const artists = state.artists.filter(function (a) {
      return a.displayName.toLowerCase().includes(q) || a.username.toLowerCase().includes(q);
    });
    const releases = state.releases.filter(function (r) {
      return (
        r.title.toLowerCase().includes(q) ||
        (r.genre || "").toLowerCase().includes(q) ||
        (r.artist && r.artist.displayName.toLowerCase().includes(q)) ||
        r.tracks.some(function (t) { return t.title.toLowerCase().includes(q); })
      );
    });
    const tracks = allTracks().filter(function (t) {
      return t.title.toLowerCase().includes(q);
    });
    if (!artists.length && !releases.length && !tracks.length) {
      html += '<div class="hint">No results for "' + esc(state.query) + '"</div>';
      return html;
    }
    if (artists.length) {
      html += '<h2 class="section-title">Artists</h2><div class="row">' + artists.map(artistCard).join("") + "</div>";
    }
    if (releases.length) {
      html += '<h2 class="section-title">Releases</h2><div class="row">' + releases.map(stationCard).join("") + "</div>";
    }
    if (tracks.length) {
      html += '<h2 class="section-title">Tracks</h2>' + tracks.slice(0, 40).map(function (t) { return trackRow(t); }).join("");
    }
    return html;
  }

  function renderLibrary() {
    let html = '<h2 class="section-title" style="font-size:30px;margin-top:12px">Library</h2>';
    const tracks = allTracks();
    const recent = state.recentIds
      .map(function (id) {
        return tracks.find(function (t) {
          return t.id === id;
        });
      })
      .filter(Boolean);
    if (recent.length) {
      html += '<h2 class="section-title">Recently Played</h2>' + recent.map(function (t) { return trackRow(t); }).join("");
    }
    if (state.artists.length) {
      html += '<h2 class="section-title">Artists</h2>' + state.artists.map(function (a) {
        return '<div class="track-row" data-artist="' + esc(a.id) + '">' +
          (a.avatarUrl ? '<img class="cover" style="border-radius:50%" src="' + esc(a.avatarUrl) + '" alt="" />' : '<div class="cover-placeholder"></div>') +
          '<div class="info"><div class="t">' + esc(a.displayName) + (a.verified ? ' <span class="verified">✓</span>' : "") + '</div><div class="s">Artist</div></div></div>';
      }).join("");
    }
    if (state.releases.length) {
      html += '<h2 class="section-title">All Approved Releases</h2>' + state.releases.map(function (r) {
        return '<div class="track-row" data-release="' + esc(r.id) + '">' + coverImg(r.coverUrl, "cover") +
          '<div class="info"><div class="t">' + esc(r.title) + '</div><div class="s">' + esc(r.releaseType + " · " + r.tracks.length + " track" + (r.tracks.length === 1 ? "" : "s")) + '</div></div></div>';
      }).join("");
    }
    if (!recent.length && !state.releases.length) {
      html += '<div class="hint">Your library is empty. Play approved CVNT releases to fill it.</div>';
    }
    return html;
  }

  function renderArtist() {
    const artist = state.artists.find(function (a) { return a.id === state.artistId; });
    if (!artist) return '<div class="hint">Artist not found.</div>';
    const releases = state.releases.filter(function (r) { return r.artistId === artist.id; });
    let html = '<div class="artist-hero">' +
      (artist.bannerUrl ? '<img class="banner" src="' + esc(artist.bannerUrl) + '" alt="banner" />' : "") +
      '<button class="back-btn" id="backBtn">‹</button></div>' +
      '<div class="artist-head">' +
      (artist.avatarUrl ? '<img class="avatar" src="' + esc(artist.avatarUrl) + '" alt="" />' : '<div class="avatar-placeholder">' + esc(artist.displayName.slice(0, 1).toUpperCase()) + "</div>") +
      "<h2>" + esc(artist.displayName) + (artist.verified ? ' <span class="verified">✓</span>' : "") + "</h2>" +
      (artist.bio ? "<p>" + esc(artist.bio) + "</p>" : "") +
      (artist.logoUrl ? '<div class="logo-box"><img class="artist-logo" src="' + esc(artist.logoUrl) + '" alt="' + esc(artist.displayName) + ' logo" /></div>' : "") +
      "</div>";
    if (!releases.length) {
      html += '<div class="hint">No approved releases yet.</div>';
    }
    releases.forEach(function (r) {
      html += '<div class="release-panel"><h3>' + esc(r.title) + '</h3><div class="sub">' +
        esc([r.releaseType, r.genre, r.releaseDate].filter(Boolean).join(" · ")) + "</div>" +
        r.tracks.map(function (t) { return trackRow(t); }).join("") + "</div>";
    });
    return html;
  }

  function render() {
    if (state.artistId) {
      view.innerHTML = renderArtist();
      tabbar.style.display = "none";
    } else {
      tabbar.style.display = "flex";
      view.innerHTML = state.tab === "home" ? renderHome() : state.tab === "search" ? renderSearch() : renderLibrary();
    }
    document.querySelectorAll(".tab[data-tab]").forEach(function (btn) {
      btn.classList.toggle("active", btn.dataset.tab === state.tab);
    });
    bind();
    renderMini();
  }

  function bind() {
    view.querySelectorAll("[data-artist]").forEach(function (el) {
      el.addEventListener("click", function () {
        state.artistId = el.getAttribute("data-artist");
        render();
        window.scrollTo(0, 0);
      });
    });
    view.querySelectorAll("[data-release]").forEach(function (el) {
      el.addEventListener("click", function () {
        const r = state.releases.find(function (x) { return x.id === el.getAttribute("data-release"); });
        if (!r) return;
        if (r.tracks.length) playTrack(r.tracks[0], r);
        else if (r.artist) {
          state.artistId = r.artist.id;
          render();
        }
      });
    });
    view.querySelectorAll("[data-track]").forEach(function (el) {
      el.addEventListener("click", function () {
        const t = allTracks().find(function (x) { return x.id === el.getAttribute("data-track"); });
        if (!t) return;
        playTrack(t, findReleaseForTrack(t));
      });
    });
    const back = document.getElementById("backBtn");
    if (back) {
      back.addEventListener("click", function () {
        state.artistId = null;
        render();
      });
    }
    const search = document.getElementById("searchInput");
    if (search) {
      search.addEventListener("input", function () {
        state.query = search.value;
        const pos = search.selectionStart;
        render();
        const next = document.getElementById("searchInput");
        if (next) {
          next.focus();
          next.setSelectionRange(pos, pos);
        }
      });
    }
    const retry = document.getElementById("retryBtn");
    if (retry) retry.addEventListener("click", loadCatalog);
  }

  function updateMediaSession(track, release) {
    if (!("mediaSession" in navigator)) return;
    try {
      const artwork = release && release.coverUrl ? [{ src: release.coverUrl, sizes: "512x512" }] : [];
      navigator.mediaSession.metadata = new MediaMetadata({
        title: track.title,
        artist: (release && release.artist ? release.artist.displayName : track.artistName) || "CVNT Artist",
        album: release ? release.title : track.releaseTitle,
        artwork: artwork
      });
      navigator.mediaSession.setActionHandler("play", function () { audio.play(); });
      navigator.mediaSession.setActionHandler("pause", function () { audio.pause(); });
      navigator.mediaSession.setActionHandler("nexttrack", nextTrack);
      navigator.mediaSession.setActionHandler("previoustrack", prevTrack);
    } catch (_) {}
  }

  function playTrack(track, release) {
    state.current = { track: track, release: release };
    state.queue = release ? release.tracks : [track];
    audio.src = track.audioUrl;
    audio.play().catch(function () {});
    api.incrementPlayCount(track.id);
    state.recentIds = [track.id].concat(state.recentIds.filter(function (id) { return id !== track.id; })).slice(0, 20);
    saveRecent(state.recentIds);
    updateMediaSession(track, release);
    renderMini();
    renderNowPlaying();
  }

  function nextTrack() {
    if (!state.current) return;
    const idx = state.queue.findIndex(function (t) { return t.id === state.current.track.id; });
    if (idx >= 0 && idx < state.queue.length - 1) {
      playTrack(state.queue[idx + 1], state.current.release);
    }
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

  function renderMini() {
    if (!state.current) {
      mini.hidden = true;
      return;
    }
    const t = state.current.track;
    const r = state.current.release;
    mini.hidden = false;
    mini.innerHTML =
      coverImg(r && r.coverUrl, "") +
      '<div class="info"><div class="t">' + esc(t.title) + '</div><div class="s">' + esc((r && r.artist ? r.artist.displayName : t.artistName) || "CVNT Artist") + "</div></div>" +
      '<button id="miniPlay">' + (audio.paused ? "▶" : "❚❚") + "</button>";
    mini.onclick = function (e) {
      if (e.target && e.target.id === "miniPlay") {
        e.stopPropagation();
        togglePlay();
      } else {
        openSheet();
      }
    };
  }

  function openSheet() {
    if (!state.current) return;
    nowPlaying.hidden = false;
    renderNowPlaying();
  }

  function closeSheet() {
    nowPlaying.hidden = true;
    sheet.innerHTML = "";
  }

  function renderNowPlaying() {
    if (nowPlaying.hidden || !state.current) return;
    const t = state.current.track;
    const r = state.current.release;
    const artistName = (r && r.artist ? r.artist.displayName : t.artistName) || "CVNT Artist";
    sheet.innerHTML =
      '<div class="sheet-label"><span>NOW PLAYING</span><button class="close-sheet" id="closeSheet">⌄</button></div>' +
      '<div class="sheet-art">' +
      animatedCoverHtml(r ? r.animatedCoverUrl : null, r ? r.coverUrl : t.coverUrl, "np-art") +
      "</div>" +
      "<h2>" + esc(t.title) + (t.explicit ? '<span class="explicit">E</span>' : "") + "</h2>" +
      '<div class="sub">' + esc(artistName + (r ? " · " + r.title : "")) + "</div>" +
      '<input id="npRange" type="range" min="0" max="1000" value="0" />' +
      '<div class="times"><span id="npPos">0:00</span><span id="npDur">' + esc(fmt(t.durationMs)) + "</span></div>" +
      '<div class="controls"><button id="npPrev">⏮</button><button id="npPlay" class="play">' + (audio.paused ? "▶" : "❚❚") + '</button><button id="npNext">⏭</button></div>';
    document.getElementById("closeSheet").onclick = closeSheet;
    document.getElementById("npPlay").onclick = togglePlay;
    document.getElementById("npPrev").onclick = prevTrack;
    document.getElementById("npNext").onclick = nextTrack;
    const range = document.getElementById("npRange");
    range.oninput = function () {
      if (audio.duration && isFinite(audio.duration)) {
        audio.currentTime = (range.value / 1000) * audio.duration;
      }
    };
    updateTimeUi();
  }

  function updateTimeUi() {
    const range = document.getElementById("npRange");
    if (!range) return;
    const dur = audio.duration && isFinite(audio.duration) ? audio.duration : 0;
    const pos = audio.currentTime || 0;
    if (document.activeElement !== range) range.value = dur ? String(Math.round((pos / dur) * 1000)) : "0";
    document.getElementById("npPos").textContent = fmt(pos * 1000) || "0:00";
    document.getElementById("npDur").textContent = fmt(dur * 1000) || fmt(state.current ? state.current.track.durationMs : 0);
  }

  function togglePlay() {
    if (!state.current) return;
    if (audio.paused) audio.play().catch(function () {});
    else audio.pause();
  }

  audio.addEventListener("play", function () {
    const p = document.getElementById("npPlay");
    if (p) p.textContent = "❚❚";
    if (state.current) renderMini();
  });
  audio.addEventListener("pause", function () {
    const p = document.getElementById("npPlay");
    if (p) p.textContent = "▶";
    if (state.current) renderMini();
  });
  audio.addEventListener("timeupdate", updateTimeUi);
  audio.addEventListener("loadedmetadata", updateTimeUi);
  audio.addEventListener("ended", function () {
    const idx = state.current ? state.queue.findIndex(function (t) { return t.id === state.current.track.id; }) : -1;
    if (state.current && idx >= 0 && idx < state.queue.length - 1) nextTrack();
  });

  tabbar.addEventListener("click", function (e) {
    const btn = e.target.closest("[data-tab]");
    if (!btn) return;
    state.tab = btn.dataset.tab;
    state.artistId = null;
    render();
  });

  nowPlaying.addEventListener("click", function (e) {
    if (e.target === nowPlaying) closeSheet();
  });

  const studio = document.getElementById("studioLink");
  studio.hidden = false;
  studio.href = "../cvnt-web/index.html";

  if ("serviceWorker" in navigator) {
    window.addEventListener("load", function () {
      navigator.serviceWorker.register("sw.js").catch(function () {});
    });
  }

  loadCatalog();
})();
