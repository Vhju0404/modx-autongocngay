let liveAccId = "";
let liveDragging = false;

function openLiveView(id) {
  const acc = (appState && appState.accounts || []).find((a) => a.id === id);
  if (!acc || !acc.running) {
    return showToast("Tài khoản phải đang chạy mới xem được Live View!", true);
  }
  liveAccId = id;
  document.getElementById("liveTitle").textContent = `👁 Live View — ${acc.user} (${acc.charName})`;
  const img = document.getElementById("liveImg");
  img.src = `/api/live/stream?id=${encodeURIComponent(id)}&fps=25&t=${Date.now()}`;
  openModal("modalLive");
}

function stopLiveStream() {
  const img = document.getElementById("liveImg");
  if (img) img.src = "";
  liveAccId = "";
  liveDragging = false;
}

function closeLiveView() {
  stopLiveStream();
  closeModal("modalLive");
}

function liveCoords(evt) {
  const img = document.getElementById("liveImg");
  const rect = img.getBoundingClientRect();
  const natW = img.naturalWidth || 320;
  const natH = img.naturalHeight || 360;
  const x = Math.round(((evt.clientX - rect.left) / Math.max(1, rect.width)) * natW);
  const y = Math.round(((evt.clientY - rect.top) / Math.max(1, rect.height)) * natH);
  return {
    x: Math.max(0, Math.min(natW - 1, x)),
    y: Math.max(0, Math.min(natH - 1, y)),
  };
}

function sendLiveInput(payload) {
  if (!liveAccId) return;
  apiPost("/api/live/input", Object.assign({ id: liveAccId }, payload));
}

function sendLiveKey(code) {
  sendLiveInput({ type: "key", key: String(code) });
}

async function sendLiveChat() {
  if (!liveAccId) return;
  const inp = document.getElementById("liveChatInput");
  const txt = (inp.value || "").trim();
  if (!txt) return;
  inp.value = "";
  await apiPost("/api/accounts/action", { action: "cmd", ids: [liveAccId], cmd: "chat", arg: txt });
}

document.addEventListener("DOMContentLoaded", () => {
  const img = document.getElementById("liveImg");
  if (!img) return;
  img.addEventListener("mousedown", (e) => {
    if (!liveAccId || e.button !== 0) return;
    liveDragging = true;
    const p = liveCoords(e);
    sendLiveInput({ type: "down", x: String(p.x), y: String(p.y) });
  });
  window.addEventListener("mousemove", (e) => {
    if (!liveDragging || !liveAccId) return;
    const p = liveCoords(e);
    sendLiveInput({ type: "move", x: String(p.x), y: String(p.y) });
  });
  window.addEventListener("mouseup", (e) => {
    if (!liveDragging || !liveAccId) return;
    liveDragging = false;
    const p = liveCoords(e);
    sendLiveInput({ type: "up", x: String(p.x), y: String(p.y) });
  });

  window.addEventListener("keydown", (e) => {
    if (!liveAccId) return;
    const tag = (document.activeElement && document.activeElement.tagName || "").toLowerCase();
    if (tag === "input" || tag === "textarea" || tag === "select") return;
    if (e.key === "Shift" || e.key === "Control" || e.key === "Alt" || e.key === "Meta") return;
    const map = {
      ArrowUp: -1, ArrowDown: -2, ArrowLeft: -3, ArrowRight: -4,
      Enter: -5, F1: -6, F2: -7, Backspace: -8, Escape: -7,
    };
    if (map[e.key] !== undefined) {
      e.preventDefault();
      sendLiveKey(map[e.key]);
    } else if (e.key.length === 1) {
      e.preventDefault();
      sendLiveKey(e.key.charCodeAt(0));
    }
  });
});

window.addEventListener("beforeunload", stopLiveStream);
