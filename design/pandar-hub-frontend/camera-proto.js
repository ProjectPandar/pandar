// 多摄像头与交互式触摸屏幕原型交互（本地离线运行，零外部依赖）
(function () {
  function initCameraWidget(root) {
    const tabs = Array.from(root.querySelectorAll("[data-cam-tab]"));
    const panels = Array.from(root.querySelectorAll("[data-cam-panel]"));
    const touchToggle = root.querySelector("[data-cam-touch-toggle]");
    const touchBadge = root.querySelector("[data-cam-touch-status]");
    const pipBtn = root.querySelector("[data-cam-pip]");
    const touchSurfaces = Array.from(root.querySelectorAll("[data-cam-touch-surface]"));
    const lockBanner = root.querySelector("[data-cam-lock-banner]");

    function activePanel() {
      return panels.find((p) => !p.hidden) || panels[0];
    }

    function isTouchArmed() {
      return !touchToggle || touchToggle.getAttribute("aria-pressed") === "true";
    }

    function syncControls() {
      const current = activePanel();
      const touchCapable = current && current.dataset.touchSupported === "true";
      if (touchToggle) touchToggle.hidden = !touchCapable;
      if (pipBtn) pipBtn.hidden = !!touchCapable;
      const armed = isTouchArmed();
      touchSurfaces.forEach((surface) => {
        surface.setAttribute("data-touch-armed", armed ? "true" : "false");
      });
      if (lockBanner) {
        lockBanner.hidden = !touchCapable || armed;
      }
      if (touchBadge) {
        touchBadge.hidden = !touchCapable;
        if (touchCapable && !touchBadge.dataset.touched) {
          touchBadge.textContent = armed ? "480×320 · 点击或拖拽发送触摸事件" : "触摸已锁定 · 开启「触摸控制」后可操作";
        }
      }
    }

    function selectCamera(camId) {
      tabs.forEach((tab) => {
        tab.setAttribute("aria-selected", String(tab.dataset.camTab === camId));
      });
      panels.forEach((panel) => {
        panel.hidden = panel.dataset.camPanel !== camId;
      });
      syncControls();
    }

    tabs.forEach((tab) => {
      tab.addEventListener("click", () => selectCamera(tab.dataset.camTab));
    });

    if (touchToggle) {
      touchToggle.addEventListener("click", () => {
        const next = touchToggle.getAttribute("aria-pressed") !== "true";
        touchToggle.setAttribute("aria-pressed", String(next));
        const label = touchToggle.querySelector("[data-touch-label]");
        if (label) label.textContent = next ? "触摸已开启" : "开启触摸";
        if (touchBadge) delete touchBadge.dataset.touched;
        syncControls();
      });
    }

    touchSurfaces.forEach((surface) => {
      let dragging = false;
      function emit(action, clientX, clientY) {
        if (!isTouchArmed()) return;
        const rect = surface.getBoundingClientRect();
        const nx = Math.max(0, Math.min(1, (clientX - rect.left) / rect.width));
        const ny = Math.max(0, Math.min(1, (clientY - rect.top) / rect.height));
        const px = Math.round(nx * 480);
        const py = Math.round(ny * 320);
        if (action === "down") {
          const ring = document.createElement("span");
          ring.className = "cam-touch-ring";
          ring.style.left = (nx * 100).toFixed(2) + "%";
          ring.style.top = (ny * 100).toFixed(2) + "%";
          surface.appendChild(ring);
          setTimeout(() => ring.remove(), 450);
        }
        if (touchBadge) {
          touchBadge.dataset.touched = "1";
          touchBadge.textContent = "POST /cameras/gui/touch · " + action + " (" + px + ", " + py + ")";
        }
      }
      surface.addEventListener("pointerdown", (e) => {
        if (!isTouchArmed()) return;
        e.preventDefault();
        dragging = true;
        emit("down", e.clientX, e.clientY);
      });
      surface.addEventListener("pointermove", (e) => {
        if (!dragging) return;
        emit("move", e.clientX, e.clientY);
      });
      window.addEventListener("pointerup", (e) => {
        if (!dragging) return;
        dragging = false;
        emit("up", e.clientX, e.clientY);
      });
    });

    syncControls();
  }

  function init() {
    document.querySelectorAll("[data-cam-widget]").forEach(initCameraWidget);
  }
  if (document.readyState === "loading") document.addEventListener("DOMContentLoaded", init);
  else init();
})();
