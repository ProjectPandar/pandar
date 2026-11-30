// 多摄像头、手动触发拉流与网络异常自动重试原型交互（本地离线运行，零外部依赖）
(function () {
  const BACKOFF_SECONDS = [1, 2, 4, 8, 15];
  const MAX_RETRIES = BACKOFF_SECONDS.length;

  function initCameraWidget(root) {
    const tabs = Array.from(root.querySelectorAll("[data-cam-tab]"));
    const panels = Array.from(root.querySelectorAll("[data-cam-panel]"));
    const touchToggle = root.querySelector("[data-cam-touch-toggle]");
    const touchBadge = root.querySelector("[data-cam-touch-status]");
    const pipBtn = root.querySelector("[data-cam-pip]");
    const touchSurfaces = Array.from(root.querySelectorAll("[data-cam-touch-surface]"));
    const lockBanner = root.querySelector("[data-cam-lock-banner]");

    const statusBadge = root.querySelector("[data-cam-stream-badge]");
    const statusText = root.querySelector("[data-cam-stream-badge-text]");
    const actionsBar = root.querySelector("[data-cam-actions]");
    const overlays = {
      idle: root.querySelector('[data-cam-overlay="idle"]'),
      connecting: root.querySelector('[data-cam-overlay="connecting"]'),
      retrying: root.querySelector('[data-cam-overlay="retrying"]'),
      failed: root.querySelector('[data-cam-overlay="failed"]'),
    };
    const retryAttemptEls = Array.from(root.querySelectorAll("[data-cam-retry-attempt]"));
    const retryCountdownEl = root.querySelector("[data-cam-retry-countdown]");
    const retryErrorEl = root.querySelector("[data-cam-retry-error]");

    let streamState = root.dataset.initialStreamState || "live";
    let retryAttempt = Number(root.dataset.initialRetryAttempt || "0");
    let timerId = null;
    let countdownId = null;

    function clearTimers() {
      if (timerId !== null) {
        clearTimeout(timerId);
        timerId = null;
      }
      if (countdownId !== null) {
        clearInterval(countdownId);
        countdownId = null;
      }
    }

    function activePanel() {
      return panels.find((p) => !p.hidden) || panels[0];
    }

    function isTouchArmed() {
      return !touchToggle || touchToggle.getAttribute("aria-pressed") === "true";
    }

    function syncStreamUI() {
      if (statusBadge) {
        statusBadge.setAttribute("data-state", streamState);
      }
      if (statusText) {
        if (streamState === "idle") statusText.textContent = "待开启";
        else if (streamState === "connecting") statusText.textContent = "连接中...";
        else if (streamState === "live") statusText.textContent = "实时";
        else if (streamState === "retrying") {
          statusText.textContent = "重试中 (" + retryAttempt + "/" + MAX_RETRIES + ")";
        } else if (streamState === "failed") statusText.textContent = "连接失败";
      }
      Object.keys(overlays).forEach((key) => {
        const el = overlays[key];
        if (el) el.hidden = streamState !== key;
      });
      if (actionsBar) {
        actionsBar.hidden = streamState === "idle";
      }
      retryAttemptEls.forEach((el) => {
        el.textContent = retryAttempt + "/" + MAX_RETRIES;
      });
    }

    function startConnecting(options) {
      const opts = options || {};
      clearTimers();
      if (!opts.keepAttempt) retryAttempt = 0;
      streamState = "connecting";
      syncStreamUI();
      timerId = setTimeout(() => {
        timerId = null;
        if (opts.willFail) {
          scheduleRetry("net::ERR_HTTP2_PROTOCOL_ERROR on camera.mp4");
        } else {
          retryAttempt = 0;
          streamState = "live";
          syncStreamUI();
        }
      }, 650);
    }

    function scheduleRetry(reason) {
      clearTimers();
      if (retryAttempt >= MAX_RETRIES) {
        streamState = "failed";
        if (retryErrorEl && reason) retryErrorEl.textContent = reason;
        syncStreamUI();
        return;
      }
      retryAttempt += 1;
      streamState = "retrying";
      let secondsLeft = BACKOFF_SECONDS[retryAttempt - 1] || 15;
      if (retryErrorEl && reason) retryErrorEl.textContent = reason;
      if (retryCountdownEl) retryCountdownEl.textContent = secondsLeft + "s 后自动重连";
      syncStreamUI();

      countdownId = setInterval(() => {
        secondsLeft -= 1;
        if (secondsLeft > 0) {
          if (retryCountdownEl) retryCountdownEl.textContent = secondsLeft + "s 后自动重连";
        } else {
          clearTimers();
          if (retryCountdownEl) retryCountdownEl.textContent = "正在重连...";
          // 演示中前 2 次继续失败展示退避，第 3 次自动恢复（或由按钮手动控制）
          const shouldContinueFail = retryAttempt < 3;
          timerId = setTimeout(() => {
            timerId = null;
            if (shouldContinueFail) {
              scheduleRetry(reason);
            } else {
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
      syncStreamUI();
    }

    function selectCamera(camId) {
      tabs.forEach((tab) => {
        tab.setAttribute("aria-selected", String(tab.dataset.camTab === camId));
      });
      panels.forEach((panel) => {
        panel.hidden = panel.dataset.camPanel !== camId;
      });
      if (streamState !== "idle") {
        startConnecting();
      }
      syncControls();
    }

    tabs.forEach((tab) => {
      tab.addEventListener("click", () => selectCamera(tab.dataset.camTab));
    });

    root.querySelectorAll("[data-cam-start]").forEach((btn) => {
      btn.addEventListener("click", () => startConnecting());
    });

    root.querySelectorAll("[data-cam-stop]").forEach((btn) => {
      btn.addEventListener("click", () => stopStream());
    });

    root.querySelectorAll("[data-cam-reload]").forEach((btn) => {
      btn.addEventListener("click", () => startConnecting());
    });

    root.querySelectorAll("[data-cam-retry-now]").forEach((btn) => {
      btn.addEventListener("click", () => startConnecting({ keepAttempt: false }));
    });

    root.querySelectorAll("[data-cam-sim-error]").forEach((btn) => {
      btn.addEventListener("click", () => {
        scheduleRetry("net::ERR_HTTP2_PROTOCOL_ERROR on camera.mp4");
      });
    });

    root.querySelectorAll("[data-cam-sim-exhaust]").forEach((btn) => {
      btn.addEventListener("click", () => {
        clearTimers();
        retryAttempt = MAX_RETRIES;
        streamState = "failed";
        if (retryErrorEl) retryErrorEl.textContent = "net::ERR_HTTP2_PROTOCOL_ERROR on camera.mp4";
        syncStreamUI();
      });
    });

    root.querySelectorAll("[data-cam-sim-recover]").forEach((btn) => {
      btn.addEventListener("click", () => {
        clearTimers();
        retryAttempt = 0;
        streamState = "live";
        syncStreamUI();
      });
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
        if (!isTouchArmed() || streamState !== "live") return;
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
        if (!isTouchArmed() || streamState !== "live") return;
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
