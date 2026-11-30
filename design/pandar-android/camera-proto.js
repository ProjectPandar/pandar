/* Android multi-camera & interactive touch prototype (100% offline) */
(function () {
  function initWidget(root) {
    var tabs = Array.prototype.slice.call(root.querySelectorAll("[data-cam-tab]"));
    var panels = Array.prototype.slice.call(root.querySelectorAll("[data-cam-panel]"));
    var touchToggle = root.querySelector("[data-cam-touch-toggle]");
    var touchStatus = root.querySelector("[data-cam-touch-status]");
    var statusStrip = root.querySelector("[data-cam-status-strip]");
    var lockPill = root.querySelector("[data-cam-lock-pill]");
    var liveLabel = root.querySelector("[data-cam-live-label]");
    var surfaces = Array.prototype.slice.call(root.querySelectorAll("[data-cam-touch-surface]"));

    function activePanel() {
      for (var i = 0; i < panels.length; i++) {
        if (!panels[i].hidden) return panels[i];
      }
      return panels[0];
    }

    function isArmed() {
      return !touchToggle || touchToggle.getAttribute("aria-pressed") === "true";
    }

    function sync() {
      var panel = activePanel();
      var touchCapable = panel && panel.getAttribute("data-touch-supported") === "true";
      var armed = isArmed();
      if (touchToggle) touchToggle.hidden = !touchCapable;
      if (statusStrip) statusStrip.hidden = !touchCapable;
      if (lockPill) lockPill.hidden = !touchCapable || armed;
      if (liveLabel && panel) {
        liveLabel.textContent = panel.getAttribute("data-live-label") || "LIVE";
      }
      surfaces.forEach(function (s) {
        s.setAttribute("data-touch-armed", armed ? "true" : "false");
      });
      if (touchStatus && touchCapable && !touchStatus.getAttribute("data-touched")) {
        touchStatus.textContent = armed
          ? "480×320 · 点击或拖拽发送触屏事件（FIFO 顺序队列）"
          : "触摸已锁定（防滑动误触）· 开启触摸或进入全屏操作";
      }
    }

    function selectCamera(camId) {
      tabs.forEach(function (t) {
        t.setAttribute("aria-selected", t.getAttribute("data-cam-tab") === camId ? "true" : "false");
      });
      panels.forEach(function (p) {
        p.hidden = p.getAttribute("data-cam-panel") !== camId;
      });
      if (touchStatus) touchStatus.removeAttribute("data-touched");
      sync();
    }

    tabs.forEach(function (tab) {
      tab.addEventListener("click", function () {
        selectCamera(tab.getAttribute("data-cam-tab"));
      });
    });

    if (touchToggle) {
      touchToggle.addEventListener("click", function () {
        var next = touchToggle.getAttribute("aria-pressed") !== "true";
        touchToggle.setAttribute("aria-pressed", next ? "true" : "false");
        var label = touchToggle.querySelector("[data-touch-label]");
        if (label) label.textContent = next ? "触摸已开启" : "开启触摸";
        if (touchStatus) touchStatus.removeAttribute("data-touched");
        sync();
      });
    }

    surfaces.forEach(function (surface) {
      var dragging = false;
      function emit(action, clientX, clientY) {
        if (!isArmed()) return;
        var frame = surface.querySelector(".camera-screen-frame") || surface;
        var rect = frame.getBoundingClientRect();
        if (rect.width <= 0 || rect.height <= 0) return;
        var nx = Math.max(0, Math.min(1, (clientX - rect.left) / rect.width));
        var ny = Math.max(0, Math.min(1, (clientY - rect.top) / rect.height));
        var px = Math.round(nx * 480);
        var py = Math.round(ny * 320);
        if (action === "down") {
          var ring = document.createElement("span");
          ring.className = "cam-touch-ring";
          ring.style.left = (nx * 100).toFixed(2) + "%";
          ring.style.top = (ny * 100).toFixed(2) + "%";
          frame.appendChild(ring);
          setTimeout(function () { ring.remove(); }, 450);
        }
        if (touchStatus) {
          touchStatus.setAttribute("data-touched", "1");
          touchStatus.textContent = "POST /cameras/gui/touch · " + action + " (" + px + ", " + py + ")";
        }
      }

      surface.addEventListener("pointerdown", function (e) {
        if (!isArmed()) return;
        e.preventDefault();
        dragging = true;
        emit("down", e.clientX, e.clientY);
      });
      surface.addEventListener("pointermove", function (e) {
        if (!dragging) return;
        emit("move", e.clientX, e.clientY);
      });
      window.addEventListener("pointerup", function (e) {
        if (!dragging) return;
        dragging = false;
        emit("up", e.clientX, e.clientY);
      });
    });

    sync();
  }

  document.querySelectorAll("[data-cam-widget]").forEach(initWidget);
})();
