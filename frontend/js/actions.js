function toggleSelectOne(id, checked) {
  if (checked) selectedIds.add(id);
  else selectedIds.delete(id);
}

function toggleSelectAll(checked) {
  selectedIds.clear();
  if (checked && appState && appState.accounts) {
    appState.accounts.forEach((a) => selectedIds.add(a.id));
  }
  document.querySelectorAll('#tbAccounts input[type="checkbox"]').forEach((c) => {
    c.checked = checked;
  });
}

function openModal(id) {
  const el = document.getElementById(id);
  if (el) el.classList.add("open");
}

function closeModal(id) {
  const el = document.getElementById(id);
  if (el) el.classList.remove("open");
}

function openAddModal() {
  document.getElementById("addUser").value = "";
  document.getElementById("addPass").value = "";
  document.getElementById("addProxy").value = "";
  document.getElementById("addNote").value = "";
  document.getElementById("addBatchText").value = "";
  setAddMode("single");
  openModal("modalAdd");
}

function setAddMode(mode) {
  addMode = mode;
  document.getElementById("paneAddSingle").style.display = mode === "single" ? "flex" : "none";
  document.getElementById("paneAddBatch").style.display = mode === "batch" ? "flex" : "none";
  document.getElementById("btnModeSingle").className = mode === "single" ? "btn btn-sm btn-primary" : "btn btn-sm btn-outline";
  document.getElementById("btnModeBatch").className = mode === "batch" ? "btn btn-sm btn-primary" : "btn btn-sm btn-outline";
}

async function submitAdd() {
  const server = document.getElementById("inServer").value;
  const proxyMode = document.getElementById("inProxyMode").value;
  let body;
  if (addMode === "batch") {
    const batch = document.getElementById("addBatchText").value.trim();
    if (!batch) return showToast("Vui lòng nhập danh sách tài khoản!", true);
    body = { batch, server, proxyMode };
  } else {
    const user = document.getElementById("addUser").value.trim();
    const pass = document.getElementById("addPass").value;
    const proxy = document.getElementById("addProxy").value.trim();
    const note = document.getElementById("addNote").value.trim();
    if (!user || !pass) return showToast("Nhập đầy đủ Tài khoản và Mật khẩu!", true);
    body = { user, pass, server, proxy, proxyMode, note };
  }
  const r = await apiPost("/api/accounts/add", body);
  if (!r.ok) return showToast(r.error || "Thêm tài khoản thất bại", true);
  closeModal("modalAdd");
  showToast(addMode === "batch" ? `Đã nhập thêm ${r.added || 0} tài khoản!` : "Đã thêm tài khoản!");
  pollState();
}

function openEditModal(id) {
  const acc = (appState && appState.accounts || []).find((a) => a.id === id);
  if (!acc) return;
  document.getElementById("editId").value = acc.id;
  document.getElementById("editUser").value = acc.user || "";
  document.getElementById("editPass").value = "";
  document.getElementById("editServer").value = String(acc.server || 0);
  document.getElementById("editProxy").value = acc.proxyPlain || acc.proxy || "";
  document.getElementById("editProxyMode").value = acc.proxySocks ? "2" : "1";
  document.getElementById("editNote").value = acc.note || "";
  openModal("modalEdit");
}

async function submitEdit() {
  const body = {
    id: document.getElementById("editId").value,
    user: document.getElementById("editUser").value.trim(),
    pass: document.getElementById("editPass").value,
    server: document.getElementById("editServer").value,
    proxy: document.getElementById("editProxy").value.trim(),
    proxyMode: document.getElementById("editProxyMode").value,
    note: document.getElementById("editNote").value.trim(),
  };
  const r = await apiPost("/api/accounts/update", body);
  if (!r.ok) return showToast(r.error || "Cập nhật thất bại", true);
  closeModal("modalEdit");
  showToast("Đã cập nhật tài khoản!");
  pollState();
}

async function accAction(id, action) {
  const body = id ? { action, ids: [id] } : { action };
  const r = await apiPost("/api/accounts/action", body);
  if (!r.ok) return showToast(r.error || "Thao tác thất bại", true);
  pollState();
}

async function batchActionSelected(action) {
  const ids = Array.from(selectedIds);
  if (!ids.length) return showToast("Hãy tích chọn ít nhất 1 tài khoản!", true);
  const r = await apiPost("/api/accounts/action", { action, ids });
  if (!r.ok) return showToast(r.error || "Thao tác thất bại", true);
  showToast(action === "start" ? `Đã xếp hàng mở ${ids.length} acc` : `Đã dừng ${ids.length} acc`);
  pollState();
}

async function deleteSelected() {
  const ids = Array.from(selectedIds);
  if (!ids.length) return showToast("Hãy tích chọn tài khoản cần xóa!", true);
  if (!confirm(`Xóa vĩnh viễn ${ids.length} tài khoản đã chọn?`)) return;
  const r = await apiPost("/api/accounts/delete", { ids });
  if (!r.ok) return showToast(r.error || "Xóa thất bại", true);
  ids.forEach((id) => selectedIds.delete(id));
  showToast(`Đã xóa ${r.deleted || 0} tài khoản`);
  pollState();
}

async function resetDailyAll() {
  if (!confirm("Làm mới trạng thái DONE và bộ đếm Ngọc/Vàng hôm nay cho TOÀN BỘ tài khoản?")) return;
  const r = await apiPost("/api/daily/reset", {});
  if (!r.ok) return showToast(r.error || "Làm mới thất bại", true);
  showToast(`Đã làm mới trạng thái ngày cho ${r.resetCount || 0} tài khoản!`);
  pollState();
}

async function resetDailySelected() {
  const ids = Array.from(selectedIds);
  if (!ids.length) return showToast("Hãy tích chọn ít nhất 1 tài khoản để làm mới!", true);
  const r = await apiPost("/api/daily/reset", { ids });
  if (!r.ok) return showToast(r.error || "Làm mới thất bại", true);
  showToast(`Đã làm mới trạng thái ngày cho ${r.resetCount || 0} tài khoản!`);
  pollState();
}

async function resetDailyOne(id) {
  const r = await apiPost("/api/daily/reset", { ids: [id] });
  if (!r.ok) return showToast(r.error || "Làm mới thất bại", true);
  showToast("Đã làm mới trạng thái ngày cho tài khoản!");
  pollState();
}

async function toggleBatch() {
  const nextOn = !(appState && appState.batchOn);
  const body = {
    batchOn: nextOn ? "1" : "0",
    threads: document.getElementById("inThreads").value || "3",
    from: document.getElementById("inFrom").value || "1",
    to: document.getElementById("inTo").value || "0",
  };
  const r = await apiPost("/api/batch", body);
  if (!r.ok) return showToast(r.error || "Không đổi được trạng thái cuốn chiếu", true);
  showToast(nextOn ? "Đã BẬT chạy cuốn chiếu Auto Ngọc Ngày!" : "Đã DỪNG cuốn chiếu");
  pollState();
}

async function saveBatchParams() {
  const body = {
    threads: document.getElementById("inThreads").value || "3",
    from: document.getElementById("inFrom").value || "1",
    to: document.getElementById("inTo").value || "0",
  };
  await apiPost("/api/batch", body);
  pollState();
}

async function toggleOptMode() {
  const cur = appState && appState.global && appState.global["ngoc.opt"] === "1";
  const r = await apiPost("/api/batch", { opt: cur ? "0" : "1" });
  if (!r.ok) return showToast(r.error || "Lỗi đổi chế độ VPS", true);
  showToast(!cur ? "Đã BẬT chế độ Siêu Nhẹ VPS" : "Đã TẮT chế độ Siêu Nhẹ VPS");
  pollState();
}

async function saveFeatures(applyAll) {
  const ids = applyAll ? [] : Array.from(selectedIds);
  if (!applyAll && !ids.length) {
    return showToast("Hãy tích chọn ít nhất 1 acc ở tab Dàn Tài Khoản trước!", true);
  }
  const mapMode = document.getElementById("rdMapCustom").checked ? "custom" : "auto";
  if (mapMode === "custom" && !pickedMapIds.length) {
    return showToast("Bạn đang chọn chế độ Map tự chọn nhưng chưa bấm chọn map nào!", true);
  }
  const body = {
    "ngoc.mapMode": mapMode,
    "ngoc.maps": pickedMapIds.join(","),
    "ngoc.smStyle": document.getElementById("cfgSmStyle").value,
    "ngoc.zone": document.getElementById("cfgZone").value || "-1",
    "ngoc.zoneChange": document.getElementById("cfgZoneChange").checked ? "1" : "0",
    "ngoc.movemode": document.getElementById("cfgMoveMode").value || "0",
    "ngoc.target": document.getElementById("cfgTarget").value || "2",
    "ngoc.pickGreen": document.getElementById("cfgPickGreen").checked ? "1" : "0",
    "ngoc.pickRuby": document.getElementById("cfgPickRuby").checked ? "1" : "0",
    "ngoc.extraPick": document.getElementById("cfgExtraPick").value.trim(),
    "ngoc.timeoutMin": document.getElementById("cfgTimeoutMin").value || "20",
    "ngoc.resetHour": document.getElementById("cfgResetHour").value || "0",
    "ngoc.finishMode": document.getElementById("cfgFinishMode").value || "0",
    "ngoc.beanHpOn": document.getElementById("cfgBeanHpOn").checked ? "1" : "0",
    "ngoc.beanHp": document.getElementById("cfgBeanHp").value || "50",
    "ngoc.beanMpOn": document.getElementById("cfgBeanMpOn").checked ? "1" : "0",
    "ngoc.beanMp": document.getElementById("cfgBeanMp").value || "20",
    "ngoc.tdlt": document.getElementById("cfgTdlt").checked ? "1" : "0",
    gap: document.getElementById("cfgGap").value || "4",
    gfx: document.getElementById("cfgGfx").value || "0",
    "cap.on": document.getElementById("cfgCapOn").checked ? "1" : "0",
    "cap.key": document.getElementById("cfgCapKey").value.trim(),
    "cap.url": document.getElementById("cfgCapUrl").value.trim(),
    force_all: applyAll ? "1" : "0",
  };
  if (!applyAll) body.ids = ids;
  const r = await apiPost("/api/config/features", body);
  if (!r.ok) return showToast(r.error || "Lưu cấu hình thất bại", true);
  showToast(applyAll ? "Đã lưu cấu hình chung cho toàn dàn!" : `Đã áp cấu hình riêng cho ${ids.length} acc!`);
  pollState();
}

async function saveCaptchaConfig(silent) {
  const body = {
    "cap.on": document.getElementById("cfgCapOn").checked ? "1" : "0",
    "cap.key": document.getElementById("cfgCapKey").value.trim(),
    "cap.url": document.getElementById("cfgCapUrl").value.trim(),
  };
  const r = await apiPost("/api/config/features", body);
  if (!r || !r.ok) {
    if (!silent) showToast((r && r.error) || "Lưu cấu hình Captcha thất bại", true);
    return false;
  }
  pollState();
  if (!silent) {
    const st = document.getElementById("lblCapStatus");
    if (st) {
      st.style.color = "#10b981";
      st.textContent = "✓ Đã lưu cấu hình Captcha";
    }
    showToast("Đã lưu cấu hình Captcha!");
  }
  return true;
}

async function checkCaptchaKey() {
  const btn = document.getElementById("btnCheckCap");
  const st = document.getElementById("lblCapStatus");
  const rawUrl = document.getElementById("cfgCapUrl").value.trim();
  const rawKey = document.getElementById("cfgCapKey").value.trim();
  if (btn) btn.disabled = true;
  if (st) {
    st.style.color = "#fbbf24";
    st.textContent = "Đang kiểm tra...";
  }
  try {
    await saveCaptchaConfig(true);
    const res = await apiPost("/api/captcha/check", { url: rawUrl, api_key: rawKey });
    if (!res || res.ok === false) {
      const msg = (res && res.error) || "Lỗi kiểm tra key";
      if (st) { st.style.color = "#ef4444"; st.textContent = `✕ ${msg}`; }
      showToast(msg, true);
      return;
    }
    const txt = res.detail ? `${res.message} · ${res.detail}` : (res.message || "Không rõ");
    if (st) {
      st.style.color = res.alive ? "#10b981" : "#ef4444";
      st.textContent = `${res.alive ? "✓" : "✕"} ${txt}`;
    }
    showToast(`Captcha: ${txt}`, !res.alive);
  } catch (err) {
    if (st) { st.style.color = "#ef4444"; st.textContent = `✕ ${String(err)}`; }
    showToast(String(err), true);
  } finally {
    if (btn) btn.disabled = false;
  }
}

async function inspectLog(id) {
  const acc = (appState && appState.accounts || []).find((a) => a.id === id);
  document.getElementById("logTitle").textContent = `📜 Nhật Ký — ${acc ? acc.user : id}`;
  document.getElementById("logContent").textContent = "Đang tải...";
  openModal("modalLog");
  try {
    const res = await fetch(`/api/logs?id=${encodeURIComponent(id)}`, { cache: "no-store" });
    const data = await res.json();
    const box = document.getElementById("logContent");
    box.textContent = data.log || "(Chưa có nhật ký)";
    box.scrollTop = box.scrollHeight;
  } catch (e) {
    document.getElementById("logContent").textContent = "Không tải được nhật ký.";
  }
}

async function trimRam() {
  const r = await apiPost("/api/sys/trim", {});
  if (r && r.ok) showToast(`Đã dọn RAM! Go ${r.goRamMb || 0}M + JVM ${r.jvmRamMb || 0}M`);
  pollState();
}

async function quitApp() {
  if (!confirm("Thoát hoàn toàn ModX HTeam Auto Ngọc Ngày và dừng tất cả tài khoản?")) return;
  await apiPost("/api/sys/quit", {});
  window.close();
}
