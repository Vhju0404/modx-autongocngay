let appState = null;
let selectedIds = new Set();
let pickedMapIds = [];
let addMode = "single";
let configLoadedOnce = false;

async function apiPost(url, data) {
  const res = await fetch(url, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(data || {}),
  });
  let payload = null;
  try { payload = await res.json(); } catch (e) { payload = { ok: false, error: `HTTP ${res.status}` }; }
  if (!res.ok && payload && payload.ok !== false) {
    payload.ok = false;
    payload.error = payload.error || `HTTP ${res.status}`;
  }
  return payload;
}

function showToast(msg, isErr) {
  const el = document.getElementById("toast");
  if (!el) return;
  el.textContent = msg;
  el.style.borderColor = isErr ? "#ef4444" : "#10b981";
  el.classList.add("show");
  clearTimeout(el._t);
  el._t = setTimeout(() => el.classList.remove("show"), 2600);
}

function fmtNum(n) {
  return Number(n || 0).toLocaleString("vi-VN");
}

function fmtShort(n) {
  const v = Number(n || 0);
  if (v >= 1e9) return (v / 1e9).toFixed(2).replace(/\.00$/, "") + " tỷ";
  if (v >= 1e6) return (v / 1e6).toFixed(2).replace(/\.00$/, "") + " tr";
  if (v >= 1e3) return (v / 1e3).toFixed(1).replace(/\.0$/, "") + "K";
  return String(v);
}

function fmtDur(sec) {
  const s = Math.max(0, Math.floor(Number(sec || 0)));
  if (s <= 0) return "";
  const m = Math.floor(s / 60);
  const r = s % 60;
  return m > 0 ? `${m}p${r < 10 ? "0" : ""}${r}s` : `${r}s`;
}

function escHtml(s) {
  return String(s || "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

function switchTab(tabId) {
  document.querySelectorAll(".tab-btn").forEach((b) => b.classList.toggle("active", b.dataset.tab === tabId));
  document.querySelectorAll(".tab-panel").forEach((p) => p.classList.toggle("active", p.id === tabId));
}

async function pollState() {
  try {
    const res = await fetch("/api/state", { cache: "no-store" });
    if (!res.ok) return;
    const data = await res.json();
    if (!data || data.ok === false) return;
    appState = data;
    renderTopMetrics();
    renderAccountsTable();
    renderStatsTable();
    if (!configLoadedOnce && appState.global) {
      fillConfigForm(appState.global);
      configLoadedOnce = true;
    }
  } catch (e) {}
}

function renderTopMetrics() {
  if (!appState) return;
  const tot = appState.totals || {};
  document.getElementById("mToday").textContent = appState.today || "--";
  document.getElementById("mDone").textContent = `${tot.doneCount || 0} / ${tot.totalCount || 0}`;
  document.getElementById("mGem").textContent = `${fmtNum(tot.gem)} (+${fmtNum(tot.gemToday)})`;
  document.getElementById("mRuby").textContent = `${fmtNum(tot.ruby)} (+${fmtNum(tot.rubyToday)})`;
  document.getElementById("mGold").textContent = fmtShort(tot.gold);
  document.getElementById("badgeAccCount").textContent = tot.totalCount || 0;

  const goMb = appState.goRamMb || 0;
  const jvmMb = appState.jvmWorkingSetMb || appState.jvmProcessMb || 0;
  const heapMb = appState.jvmHeapMb || 0;
  document.getElementById("mRam").textContent = `${goMb}M + ${jvmMb}M (H:${heapMb}M)`;

  const btnBatch = document.getElementById("btnBatchToggle");
  if (appState.batchOn) {
    btnBatch.textContent = "⏹ DỪNG CHẠY CUỐN CHIẾU";
    btnBatch.className = "btn btn-danger btn-lg";
  } else {
    btnBatch.textContent = "🚀 BẬT CHẠY CUỐN CHIẾU";
    btnBatch.className = "btn btn-primary btn-lg";
  }
  document.getElementById("lblBatchStatus").textContent =
    appState.batchText || (appState.batchOn ? "Đang điều phối luồng..." : "Đang tắt cuốn chiếu");

  const g = appState.global || {};
  if (document.activeElement !== document.getElementById("inThreads")) {
    document.getElementById("inThreads").value = g["ngoc.threads"] || "3";
  }
  if (document.activeElement !== document.getElementById("inFrom")) {
    document.getElementById("inFrom").value = g["ngoc.from"] || "1";
  }
  if (document.activeElement !== document.getElementById("inTo")) {
    document.getElementById("inTo").value = g["ngoc.to"] || "0";
  }
  const optOn = g["ngoc.opt"] === "1";
  const btnOpt = document.getElementById("btnOptMode");
  btnOpt.textContent = optOn ? "🍃 Siêu Nhẹ VPS: BẬT" : "🍃 Siêu Nhẹ VPS: TẮT";
  btnOpt.className = optOn ? "btn btn-cyan" : "btn btn-outline";

  const capStatsEl = document.getElementById("lblCapStats");
  if (capStatsEl && appState.captcha) {
    const c = appState.captcha;
    const parts = [`Đã giải: ${c.right || 0} đúng`, `${c.wrong || 0} sai`];
    if (c.errors) parts.push(`${c.errors} lỗi`);
    if (c.lastNote) parts.push(c.lastNote);
    capStatsEl.textContent = parts.join(" • ");
  }

  populateServerSelect("inServer", appState.servers || []);
  populateServerSelect("editServer", appState.servers || []);
}

function populateServerSelect(id, servers) {
  const sel = document.getElementById(id);
  if (!sel || sel.options.length === servers.length) return;
  sel.innerHTML = servers.map((s, idx) => `<option value="${idx}">${escHtml(s)}</option>`).join("");
}

function renderAccountsTable() {
  if (!appState) return;
  const wrap = document.getElementById("wrapAccounts");
  const prevTop = wrap ? wrap.scrollTop : 0;
  const tb = document.getElementById("tbAccounts");
  const q = (document.getElementById("inSearch").value || "").trim().toLowerCase();
  const filter = document.getElementById("selFilter").value;

  const list = (appState.accounts || []).filter((a) => {
    if (filter === "running" && !a.running) return false;
    if (filter === "pending" && a.dayDone) return false;
    if (filter === "done" && !a.dayDone) return false;
    if (filter === "warn" && !a.warn) return false;
    if (q) {
      const hay = `${a.id} ${a.user} ${a.charName} ${a.note} ${a.map} ${a.targetMapName} ${a.status} ${a.warn}`.toLowerCase();
      if (!hay.includes(q)) return false;
    }
    return true;
  });

  const html = list
    .map((a, idx) => {
      const checked = selectedIds.has(a.id) ? "checked" : "";
      const rowCls = a.running ? "row-running" : a.dayDone ? "row-done" : "";
      const modeBadge = a.mapMode === "custom"
        ? `<span class="badge badge-custom">Map chọn</span>`
        : `<span class="badge badge-auto">Auto SM</span>`;
      const curMapLine = a.map
        ? `<small class="text-cyan">📍 ${escHtml(a.map)} (Khu ${escHtml(a.zone)})</small>`
        : `<small class="text-muted">Đích: ${escHtml(a.targetMapName)}</small>`;
      const progBadge = a.dayDone
        ? `<span class="badge badge-done">✅ DONE (${a.gained}/${a.target})</span>`
        : `<strong class="text-gold">${a.gained}/${a.target} ngọc</strong>${a.farmSec > 0 ? `<div><small class="text-muted">⏱ ${fmtDur(a.farmSec)}</small></div>` : ""}`;
      const warnHtml = a.warn ? `<div class="text-danger">⚠ ${escHtml(a.warn)}</div>` : "";
      const gemDelta = a.gemToday > 0 ? `<span class="gain-tag text-green">(+${fmtNum(a.gemToday)})</span>` : "";
      const rubyDelta = a.rubyToday > 0 ? `<span class="gain-tag text-pink">(+${fmtNum(a.rubyToday)})</span>` : "";
      const goldDelta = a.goldToday > 0 ? `<span class="gain-tag text-gold">(+${fmtShort(a.goldToday)})</span>` : "";

      return `<tr class="${rowCls}" data-id="${a.id}">
        <td><input type="checkbox" ${checked} onchange="toggleSelectOne('${a.id}', this.checked)" /></td>
        <td>${idx + 1}</td>
        <td>
          <div><strong>${escHtml(a.user || a.id)}</strong></div>
          <small class="text-muted">${escHtml(a.charName)} • ${escHtml(a.serverName)} • ${escHtml(a.genderName)}</small>
          ${a.note ? `<div><small class="text-gold">📝 ${escHtml(a.note)}</small></div>` : ""}
        </td>
        <td>
          <div><strong>${a.power > 0 ? fmtShort(a.power) : "-"}</strong></div>
          <small class="text-muted">${a.sdgoc > 0 ? "SĐ: " + fmtNum(a.sdgoc) : ""}</small>
        </td>
        <td>
          <div>${modeBadge} <small>${escHtml(a.targetMapName)}</small></div>
          <div>${curMapLine}</div>
        </td>
        <td>${progBadge}</td>
        <td>
          <div><strong>${escHtml(a.status)}</strong></div>
          ${warnHtml}
        </td>
        <td><span class="text-green"><strong>${fmtNum(a.gem)}</strong></span>${gemDelta}</td>
        <td><span class="text-pink"><strong>${fmtNum(a.ruby)}</strong></span>${rubyDelta}</td>
        <td><span class="text-gold"><strong>${fmtShort(a.gold)}</strong></span>${goldDelta}</td>
        <td>
          <div class="group" style="gap:4px;">
            ${a.running
              ? `<button class="btn btn-sm btn-warn" onclick="accAction('${a.id}','stop')">⏹ Tắt</button>`
              : `<button class="btn btn-sm btn-primary" onclick="accAction('${a.id}','start')">▶ Mở</button>`}
            <button class="btn btn-sm btn-blue" onclick="openLiveView('${a.id}')" title="Xem Live View">👁</button>
            <button class="btn btn-sm" onclick="resetDailyOne('${a.id}')" title="Làm mới trạng thái ngày">🔄</button>
            <button class="btn btn-sm" onclick="inspectLog('${a.id}')" title="Nhật ký">📜</button>
            <button class="btn btn-sm" onclick="openEditModal('${a.id}')" title="Sửa">✏</button>
          </div>
        </td>
      </tr>`;
    })
    .join("");

  if (tb.dataset.lastHtml !== html) {
    tb.innerHTML = html || `<tr><td colspan="11" class="text-muted" style="text-align:center;padding:24px;">Chưa có tài khoản nào. Bấm <strong>➕ Thêm / Nhập Lô Acc</strong> để bắt đầu.</td></tr>`;
    tb.dataset.lastHtml = html;
    if (wrap) wrap.scrollTop = prevTop;
  }
}

function renderStatsTable() {
  if (!appState) return;
  const tot = appState.totals || {};
  document.getElementById("stTotGem").textContent = fmtNum(tot.gem);
  document.getElementById("stTotGemToday").textContent = `Nhặt hôm nay: +${fmtNum(tot.gemToday)} viên`;
  document.getElementById("stTotRuby").textContent = fmtNum(tot.ruby);
  document.getElementById("stTotRubyToday").textContent = `Nhặt hôm nay: +${fmtNum(tot.rubyToday)} viên`;
  document.getElementById("stTotGold").textContent = fmtNum(tot.gold);
  document.getElementById("stTotGoldToday").textContent = `Nhặt hôm nay: +${fmtNum(tot.goldToday)} vàng`;
  document.getElementById("stTotDone").textContent = `${tot.doneCount || 0} / ${tot.totalCount || 0} acc`;
  document.getElementById("stDayLabel").textContent = `Ngày thống kê: ${appState.today || "--"}`;

  const wrap = document.getElementById("wrapStats");
  const prevTop = wrap ? wrap.scrollTop : 0;
  const tb = document.getElementById("tbStats");
  let html = `<tr style="background:#172a3a;font-weight:700;">
    <td colspan="6">∑ TỔNG TOÀN DÀN (${tot.totalCount || 0} tài khoản)</td>
    <td class="text-green">${fmtNum(tot.gem)}</td>
    <td class="text-green">+${fmtNum(tot.gemToday)}</td>
    <td class="text-pink">${fmtNum(tot.ruby)}</td>
    <td class="text-pink">+${fmtNum(tot.rubyToday)}</td>
    <td class="text-gold">${fmtNum(tot.gold)}</td>
    <td class="text-gold">+${fmtNum(tot.goldToday)}</td>
    <td class="text-cyan">${tot.doneCount || 0}/${tot.totalCount || 0}</td>
    <td><span class="badge badge-done">TỔNG KẾT ${escHtml(appState.today)}</span></td>
  </tr>`;

  html += (appState.accounts || [])
    .map((a, idx) => `<tr>
      <td>${idx + 1}</td>
      <td><strong>${escHtml(a.user)}</strong></td>
      <td>${escHtml(a.charName)}</td>
      <td>${escHtml(a.serverName)}</td>
      <td>${escHtml(a.genderName)}</td>
      <td>${a.power > 0 ? fmtShort(a.power) : "-"}</td>
      <td class="text-green"><strong>${fmtNum(a.gem)}</strong></td>
      <td class="text-green">${a.gemToday > 0 ? "+" + fmtNum(a.gemToday) : "0"}</td>
      <td class="text-pink"><strong>${fmtNum(a.ruby)}</strong></td>
      <td class="text-pink">${a.rubyToday > 0 ? "+" + fmtNum(a.rubyToday) : "0"}</td>
      <td class="text-gold"><strong>${fmtNum(a.gold)}</strong></td>
      <td class="text-gold">${a.goldToday > 0 ? "+" + fmtNum(a.goldToday) : "0"}</td>
      <td><strong>${a.gained}/${a.target}</strong></td>
      <td>${a.dayDone ? `<span class="badge badge-done">✅ DONE</span> <small class="text-muted">${escHtml(a.doneWhy)}</small>` : `<span class="text-muted">${escHtml(a.status)}</span>`}</td>
    </tr>`)
    .join("");

  if (tb.dataset.lastHtml !== html) {
    tb.innerHTML = html;
    tb.dataset.lastHtml = html;
    if (wrap) wrap.scrollTop = prevTop;
  }
}

function fillConfigForm(g) {
  const mode = g["ngoc.mapMode"] || "auto";
  document.getElementById("rdMapAuto").checked = mode !== "custom";
  document.getElementById("rdMapCustom").checked = mode === "custom";
  document.getElementById("cfgSmStyle").value = g["ngoc.smStyle"] || "fast";
  pickedMapIds = String(g["ngoc.maps"] || "")
    .split(/[^0-9]+/)
    .filter(Boolean)
    .map((x) => parseInt(x, 10))
    .filter((x) => !isNaN(x));
  document.getElementById("cfgZone").value = g["ngoc.zone"] ?? "-1";
  document.getElementById("cfgZoneChange").checked = (g["ngoc.zoneChange"] || "1") === "1";
  document.getElementById("cfgMoveMode").value = g["ngoc.movemode"] || "0";
  document.getElementById("cfgTarget").value = g["ngoc.target"] || "2";
  document.getElementById("cfgPickGreen").checked = (g["ngoc.pickGreen"] || "1") === "1";
  document.getElementById("cfgPickRuby").checked = (g["ngoc.pickRuby"] || "0") === "1";
  document.getElementById("cfgExtraPick").value = g["ngoc.extraPick"] || "";
  document.getElementById("cfgTimeoutMin").value = g["ngoc.timeoutMin"] || "20";
  document.getElementById("cfgResetHour").value = g["ngoc.resetHour"] || "0";
  document.getElementById("cfgFinishMode").value = g["ngoc.finishMode"] || "0";
  document.getElementById("cfgBeanHpOn").checked = (g["ngoc.beanHpOn"] || "1") === "1";
  document.getElementById("cfgBeanHp").value = g["ngoc.beanHp"] || "50";
  document.getElementById("cfgBeanMpOn").checked = (g["ngoc.beanMpOn"] || "1") === "1";
  document.getElementById("cfgBeanMp").value = g["ngoc.beanMp"] || "20";
  document.getElementById("cfgTdlt").checked = (g["ngoc.tdlt"] || "0") === "1";
  document.getElementById("cfgGap").value = g["gap"] || "4";
  document.getElementById("cfgGfx").value = g["gfx"] || "0";
  const capOnEl = document.getElementById("cfgCapOn");
  if (capOnEl) capOnEl.checked = g["cap.on"] !== "0";
  const capKeyEl = document.getElementById("cfgCapKey");
  if (capKeyEl) capKeyEl.value = g["cap.key"] || "";
  const capUrlEl = document.getElementById("cfgCapUrl");
  if (capUrlEl) capUrlEl.value = g["cap.url"] || "";
  onMapModeUI();
  renderPickedMaps();
  renderMapCatalog();
}

function onMapModeUI() {
  const custom = document.getElementById("rdMapCustom").checked;
  document.getElementById("boxAutoMap").style.display = custom ? "none" : "block";
  document.getElementById("boxCustomMap").style.display = custom ? "block" : "none";
}

function renderPickedMaps() {
  const box = document.getElementById("pickedMapChips");
  if (!box) return;
  const allMaps = (appState && appState.maps) || [];
  const byId = new Map(allMaps.map((m) => [m.id, m]));
  if (!pickedMapIds.length) {
    box.innerHTML = `<span class="text-muted">Chưa chọn map nào — bấm vào các map bên dưới để thêm theo thứ tự ưu tiên.</span>`;
    return;
  }
  box.innerHTML = pickedMapIds
    .map((id, i) => {
      const m = byId.get(id);
      const lbl = m ? `${i + 1}. ${m.name} [${id}]` : `${i + 1}. Map ${id}`;
      return `<span class="map-chip">${escHtml(lbl)} <button onclick="togglePickMap(${id})" title="Bỏ chọn">✕</button></span>`;
    })
    .join("");
}

function renderMapCatalog() {
  const grid = document.getElementById("mapCatalogGrid");
  if (!grid || !appState) return;
  const reg = document.getElementById("selMapRegion").value;
  const q = (document.getElementById("inMapSearch").value || "").trim().toLowerCase();
  const list = (appState.maps || []).filter((m) => {
    if (reg !== "all" && m.region !== reg) return false;
    if (q && !`${m.id} ${m.name} ${m.region} ${m.hint}`.toLowerCase().includes(q)) return false;
    return true;
  });
  grid.innerHTML = list
    .map((m) => {
      const picked = pickedMapIds.includes(m.id);
      return `<button type="button" class="map-item ${picked ? "picked" : ""}" onclick="togglePickMap(${m.id})">
        <span class="m-name">${picked ? "✓ " : ""}${escHtml(m.name)} [${m.id}]</span>
        <span class="m-sub">${escHtml(m.region)} • ${escHtml(m.hint)}</span>
      </button>`;
    })
    .join("");
}

function togglePickMap(id) {
  const idx = pickedMapIds.indexOf(id);
  if (idx >= 0) pickedMapIds.splice(idx, 1);
  else pickedMapIds.push(id);
  renderPickedMaps();
  renderMapCatalog();
}

function clearPickedMaps() {
  pickedMapIds = [];
  renderPickedMaps();
  renderMapCatalog();
}

document.addEventListener("DOMContentLoaded", () => {
  pollState();
  setInterval(pollState, 1000);
});
