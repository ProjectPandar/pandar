/* Android multi-camera, manual trigger & auto-retry prototype (100% offline) */
(function () {
  var BACKOFF_SECONDS = [1, 2, 4, 8, 15];
  var MAX_RETRIES = BACKOFF_SECONDS.length;

  function initWidget(root) {
    var tabs = Array.prototype.slice.call(root.querySelectorAll("[data-cam-tab]"));
    var panels = Array.prototype.slice.call(root.querySelectorAll("[data-cam-panel]"));
    var touchToggle = root.querySelector("[data-cam-touch-toggle]");
    var touchStatus = root.querySelector("[data-cam-touch-status]");
    var statusStrip = root.querySelector("[data-cam-status-strip]");
    var lockPill = root.querySelector("[data-cam-lock-pill]");
    var livePill = root.querySelector("[data-cam-live-pill]");
    var liveDot = root.querySelector("[data-cam-live-dot]");
    var liveLabel = root.querySelector("[data-cam-live-label]");
    var topActions = root.querySelector("[data-cam-top-actions]");
    var surfaces = Array.prototype.slice.call(root.querySelectorAll("[data-cam-touch-surface]"));

    var overlays = {
      idle: root.querySelector('[data-cam-overlay="idle"]'),
      connecting: root.querySelector('[data-cam-overlay="connecting"]'),
      retrying: root.querySelector('[data-cam-overlay="retrying"]'),
      failed: root.querySelector('[data-cam-overlay="failed"]'),
    };
    var retryAttemptEls = Array.prototype.slice.call(root.querySelectorAll("[data-cam-retry-attempt]"));
    var retryCountdownEl = root.querySelector("[data-cam-retry-countdown]");

    var streamState = root.getAttribute("data-initial-stream-state") || "live";
    var retryAttempt = parseInt(root.getAttribute("data-initial-retry-attempt") || "0", 10);
    var defaultCamName = root.getAttribute("data-cam-name") || "摄像头";
    var timerId = null;
    var countdownId = null;

    function clearTimers() {
      if (timerId !== null) { clearTimeout(timerId); timerId = null; }
      if (countdownId !== null) { clearInterval(countdownId); countdownId = null; }
    }

    function activePanel() {
      for (var i = 0; i < panels.length; i++) {
        if (!panels[i].hidden) return panels[i];
      }
      return panels[0];
    }

    function isArmed() {
      return !touchToggle || touchToggle.getAttribute("aria-pressed") === "true";
    }

    function syncStreamUI() {
      var panel = activePanel();
      var liveText = (panel && panel.getAttribute("data-live-label")) || ("LIVE · " + defaultCamName);

      if (livePill) {
        livePill.classList.remove("retrying", "failed");
        if (streamState === "retrying") livePill.classList.add("retrying");
        if (streamState === "failed") livePill.classList.add("failed");
      }
      if (liveDot) {
        liveDot.className = "live-dot" + (streamState === "live" ? "" : " " + streamState);
      }
      if (liveLabel) {
        if (streamState === "idle") liveLabel.textContent = defaultCamName + " · 待开启";
        else if (streamState === "connecting") liveLabel.textContent = "连接中...";
        else if (streamState === "live") liveLabel.textContent = liveText;
        else if (streamState === "retrying") liveLabel.textContent = "重试中 " + retryAttempt + "/" + MAX_RETRIES;
        else if (streamState === "failed") liveLabel.textContent = "连接失败";
      }

      Object.keys(overlays).forEach(function (key) {
        if (overlays[key]) overlays[key].hidden = streamState !== key;
      });
      if (topActions) {
        topActions.hidden = streamState === "idle";
      }
      retryAttemptEls.forEach(function (el) {
        el.textContent = retryAttempt + "/" + MAX_RETRIES;
      });
    }

    function startConnecting() {
      clearTimers();
      retryAttempt = 0;
      streamState = "connecting";
      syncStreamUI();
      timerId = setTimeout(function () {
        timerId = null;
        streamState = "live";
        syncStreamUI();
      }, 650);
    }

    function scheduleRetry() {
      clearTimers();
      if (retryAttempt >= MAX_RETRIES) {
        streamState = "failed";
        syncStreamUI();
        return;
      }
      retryAttempt += 1;
      streamState = "retrying";
      var sec = BACKOFF_SECONDS[retryAttempt - 1] || 15;
      if (retryCountdownEl) retryCountdownEl.textContent = "将于 " + sec + "s 后自动重连 · 网络流中断";
      syncStreamUI();

      countdownId = setInterval(function () {
        sec -= 1;
        if (sec > 0) {
          if (retryCountdownEl) retryCountdownEl.textContent = "将于 " + sec + "s 后自动重连 · 网络流中断";
        } else {
          clearTimers();
          if (retryCountdownEl) retryCountdownEl.textContent = "正在尝试重新建立连接...";
          var shouldContinueFail = retryAttempt < 3;
          timerId = setTimeout(function () {
            timerId = null;
            if (shouldContinueFail) scheduleRetry();
            else {
              retryAttempt = 0;
              streamState = "live";
              syncStreamUI();
            }
          }, 600);
        }
      }, 1000);
    }

    function stopStream() {
      clearTimers();
      retryAttempt = 0;
      streamState = "idle";
      syncStreamUI();
    }

    function sync() {
      var panel = activePanel();
      var touchCapable = panel && panel.getAttribute("data-touch-supported") === "true";
      var armed = isArmed();
      if (touchToggle) touchToggle.hidden = !touchCapable;
      if (statusStrip) statusStrip.hidden = !touchCapable;
      if (lockPill) lockPill.hidden = !touchCapable || armed;
      surfaces.forEach(function (s) {
        s.setAttribute("data-touch-armed", armed ? "true" : "false");
      });
      if (touchStatus && touchCapable && !touchStatus.getAttribute("data-touched")) {
        touchStatus.textContent = armed
          ? "480×320 · 点击或拖拽发送触屏事件（FIFO 顺序队列）"
          : "触摸已锁定（防滑动误触）· 开启触摸或进入全屏操作";
      }
      syncStreamUI();
    }

    function selectCamera(camId) {
      tabs.forEach(function (t) {
        t.setAttribute("aria-selected", t.getAttribute("data-cam-tab") === camId ? "true" : "false");
      });
      panels.forEach(function (p) {
        p.hidden = p.getAttribute("data-cam-panel") !== camId;
      });
      if (touchStatus) touchStatus.removeAttribute("data-touched");
      if (streamState !== "idle") startConnecting();
      sync();
    }

    tabs.forEach(function (tab) {
      tab.addEventListener("click", function () {
        selectCamera(tab.getAttribute("data-cam-tab"));
      });
    });

    root.querySelectorAll("[data-cam-start]").forEach(function (btn) {
      btn.addEventListener("click", startConnecting);
    });
    root.querySelectorAll("[data-cam-stop]").forEach(function (btn) {
      btn.addEventListener("click", stopStream);
    });
    root.querySelectorAll("[data-cam-reload]").forEach(function (btn) {
      btn.addEventListener("click", startConnecting);
    });
    root.querySelectorAll("[data-cam-retry-now]").forEach(function (btn) {
      btn.addEventListener("click", startConnecting);
    });
    root.querySelectorAll("[data-cam-sim-error]").forEach(function (btn) {
      btn.addEventListener("click", scheduleRetry);
    });
    root.querySelectorAll("[data-cam-sim-exhaust]").forEach(function (btn) {
      btn.addEventListener("click", function () {
        clearTimers();
        retryAttempt = MAX_RETRIES;
        streamState = "failed";
        syncStreamUI();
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
        if (!isArmed() || streamState !== "live") return;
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
        if (!isArmed() || streamState !== "live") return;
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
