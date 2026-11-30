import { act, fireEvent, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it, vi } from "vitest";

import { PrinterInventory } from "./dashboard-inventory";
import type { Printer } from "./dashboard-types";
import {
  CameraRouteHarness,
  agent,
  printer,
  renderWithMessages,
  tenant,
} from "./dashboard-inventory.test.context";

describe("PrinterInventory", () => {
  it("replaces pause with resume when the live print task is paused", async () => {
    const pausedPrinter: Printer = {
      ...printer,
      status: "RUNNING",
      print: {
        task_generation: 3,
        error_generation: 0,
        hms: [],
        job_state: 0,
        gcode_state: "PAUSE",
        task_id: "task-1",
        subtask_id: "subtask-1",
        subtask_name: "Paused Benchy",
        gcode_file: null,
        progress_percent: 42,
        speed_level: 2,
        remaining_time_minutes: 10,
        current_layer: 12,
        total_layers: 100,
        print_error: 0,
        printer_job_id: "native-job",
      },
    };

    renderWithMessages(
      <PrinterInventory jobs={[]} onOpenReprint={() => {}} onSelectPrinter={() => {}} printers={[pausedPrinter]} agents={[agent]} nowMs={0} selectedPrinterId={null} selectedTenant={tenant} />,
      "zh",
    );

    const resumeButton = await screen.findByRole("button", { name: "恢复打印" });
    const resumeForm = resumeButton.closest("form");
    expect(resumeForm?.querySelector('input[name="action"]')).toHaveValue("resume");
    expect(screen.queryByRole("button", { name: "暂停打印" })).not.toBeInTheDocument();
  });

  it("opens camera video using the MP4 stream route with custom controls", async () => {
    const user = userEvent.setup();
    const heatingPrinter: Printer = {
      ...printer,
      nozzle_temperatures: [{ label: null, current_celsius: "27", target_celsius: "0" }],
    };

    renderWithMessages(
      <PrinterInventory jobs={[]} onOpenReprint={() => {}} onSelectPrinter={() => {}} printers={[heatingPrinter]} agents={[agent]} nowMs={0} selectedPrinterId={null} selectedTenant={tenant} />,
    );

    await user.click(await screen.findByRole("button", { name: "View camera" }));

    const video = document.querySelector("video");
    expect(video).not.toBeNull();
    expect(video?.getAttribute("aria-label")).toBe("Camera");
    expect(video).toHaveAttribute(
      "src",
      "/api/tenants/tenant-1/printers/printer-1/camera.mp4",
    );
    expect(video).not.toHaveAttribute("controls");
    expect(screen.getByRole("button", { name: "Full screen" })).toBeVisible();
  });

  it("keeps the camera stream mounted while picture in picture is active", async () => {
    const requestPictureInPicture = vi.fn().mockResolvedValue({});
    Object.defineProperty(document, "pictureInPictureEnabled", {
      configurable: true,
      value: true,
    });
    Object.defineProperty(HTMLVideoElement.prototype, "requestPictureInPicture", {
      configurable: true,
      value: requestPictureInPicture,
    });

    const user = userEvent.setup();
    const heatingPrinter: Printer = {
      ...printer,
      nozzle_temperatures: [{ label: null, current_celsius: "27", target_celsius: "0" }],
    };

    renderWithMessages(
      <PrinterInventory jobs={[]} onOpenReprint={() => {}} onSelectPrinter={() => {}} printers={[heatingPrinter]} agents={[agent]} nowMs={0} selectedPrinterId={null} selectedTenant={tenant} />,
    );

    await user.click(await screen.findByRole("button", { name: "View camera" }));
    const dialog = await screen.findByRole("dialog", { name: "Camera" });
    // The console already streams an inline preview; the dialog owns the persistent stream.
    const video = dialog.querySelector("video");
    expect(video).not.toBeNull();

    await user.click(within(dialog).getByRole("button", { name: "Picture in picture" }));

    await waitFor(() => expect(requestPictureInPicture).toHaveBeenCalledOnce());
    await waitFor(() => expect(screen.queryByRole("dialog")).not.toBeInTheDocument());
    expect(video?.isConnected).toBe(true);
    expect(screen.getByRole("button", { name: "Light Off" })).toBeEnabled();

    act(() => video?.dispatchEvent(new Event("leavepictureinpicture")));
    await waitFor(() => expect(video?.isConnected).toBe(false));

    Reflect.deleteProperty(document, "pictureInPictureEnabled");
    Reflect.deleteProperty(HTMLVideoElement.prototype, "requestPictureInPicture");
  });

  it("keeps picture in picture mounted when the devices page unmounts", async () => {
    const requestPictureInPicture = vi.fn().mockResolvedValue({});
    Object.defineProperty(document, "pictureInPictureEnabled", {
      configurable: true,
      value: true,
    });
    Object.defineProperty(HTMLVideoElement.prototype, "requestPictureInPicture", {
      configurable: true,
      value: requestPictureInPicture,
    });

    const user = userEvent.setup();
    renderWithMessages(<CameraRouteHarness />);

    await user.click(await screen.findByRole("button", { name: "View camera" }));
    const video = document.querySelector("video");
    await user.click(screen.getByRole("button", { name: "Picture in picture" }));
    await waitFor(() => expect(requestPictureInPicture).toHaveBeenCalledOnce());

    await user.click(screen.getByRole("button", { name: "Go to jobs" }));

    expect(screen.getByText("Jobs page")).toBeVisible();
    expect(screen.queryByRole("button", { name: "View camera" })).not.toBeInTheDocument();
    expect(video?.isConnected).toBe(true);

    act(() => video?.dispatchEvent(new Event("leavepictureinpicture")));
    await waitFor(() => expect(video?.isConnected).toBe(false));

    Reflect.deleteProperty(document, "pictureInPictureEnabled");
    Reflect.deleteProperty(HTMLVideoElement.prototype, "requestPictureInPicture");
  });

  it("sends explicit light-off controls when chamber light is on", () => {
    const heatingPrinter: Printer = {
      ...printer,
      nozzle_temperatures: [{ label: null, current_celsius: "27", target_celsius: "0" }],
      chamber_light_on: true,
    };

    renderWithMessages(
      <PrinterInventory jobs={[]} onOpenReprint={() => {}} onSelectPrinter={() => {}} printers={[heatingPrinter]} agents={[agent]} nowMs={0} selectedPrinterId={null} selectedTenant={tenant} />,
    );

    const lightForm = screen.getByRole("button", { name: "Light On" }).closest("form");
    expect(lightForm?.querySelector('input[name="action"]')).toHaveValue("set_chamber_light");
    expect(lightForm?.querySelector('input[name="light_on"]')).toHaveValue("false");
  });

  it("renders dynamic cameras from API, switches streams, and dispatches touch events", async () => {
    const fetchMock = vi.fn().mockResolvedValue(new Response(null, { status: 204 }));
    vi.stubGlobal("fetch", fetchMock);

    try {
      const multiCamPrinter: Printer = {
        ...printer,
        printer_family: "moonraker",
        model: "Snapmaker U1",
        cameras: [
          {
            id: "cam-case-uuid",
            name: "case",
            aspect_ratio: "16:9",
            touch_supported: false,
          },
          {
            id: "cam-gui-uuid",
            name: "gui",
            aspect_ratio: "480:320",
            touch_supported: true,
          },
        ],
      };

      renderWithMessages(
        <PrinterInventory
          jobs={[]}
          onOpenReprint={() => {}}
          onSelectPrinter={() => {}}
          printers={[multiCamPrinter]}
          agents={[agent]}
          nowMs={0}
          selectedPrinterId={null}
          selectedTenant={tenant}
        />,
      );

      // Inline preview starts idle (manual trigger) without auto-streaming
      const user = userEvent.setup();
      expect(document.querySelector("video")).toBeNull();
      expect(screen.getByText("Standby")).toBeVisible();
      expect(screen.getByRole("button", { name: "View camera (2)" })).toBeVisible();

      // Switching camera while idle keeps streaming off until explicitly triggered
      await user.click(screen.getByRole("tab", { name: "gui" }));
      expect(screen.queryByRole("img", { name: "gui" })).not.toBeInTheDocument();
      expect(screen.getByText("Standby")).toBeVisible();
      await user.click(screen.getByRole("tab", { name: "case" }));
      expect(document.querySelector("video")).toBeNull();

      // Clicking start mounts the first camera's MP4 video with dynamic camera_id
      await user.click(screen.getByRole("button", { name: "Click to load live view" }));
      const initialVideo = document.querySelector("video");
      expect(initialVideo).toHaveAttribute(
        "src",
        "/api/tenants/tenant-1/printers/printer-1/camera.mp4?camera_id=cam-case-uuid",
      );

      // Switch to dynamic touch-capable camera while active starts the new camera stream
      await user.click(screen.getByRole("tab", { name: "gui" }));
      const touchImg = screen.getByRole("img", { name: "gui" });
      expect(touchImg).toHaveAttribute(
        "src",
        "/api/tenants/tenant-1/printers/printer-1/camera.mjpeg?camera_id=cam-gui-uuid&_attempt=1",
      );

      // Simulate pointer down & up inside the rendered 480:320 surface
      const surface = screen.getByRole("application", { name: "gui" });
      vi.spyOn(touchImg, "getBoundingClientRect").mockReturnValue({
        x: 0,
        y: 0,
        left: 0,
        top: 0,
        right: 480,
        bottom: 320,
        width: 480,
        height: 320,
        toJSON: () => ({}),
      });
      fireEvent.pointerDown(surface, { button: 0, clientX: 240, clientY: 160, pointerId: 1 });
      fireEvent.pointerUp(surface, { button: 0, clientX: 240, clientY: 160, pointerId: 1 });

      await waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(2));
      expect(fetchMock).toHaveBeenNthCalledWith(
        1,
        "/api/tenants/tenant-1/printers/printer-1/cameras/cam-gui-uuid/touch",
        expect.objectContaining({
          method: "POST",
          body: JSON.stringify({ action: "down", x: 0.5, y: 0.5 }),
        }),
      );
      expect(fetchMock).toHaveBeenNthCalledWith(
        2,
        "/api/tenants/tenant-1/printers/printer-1/cameras/cam-gui-uuid/touch",
        expect.objectContaining({
          method: "POST",
          body: JSON.stringify({ action: "up", x: 0.5, y: 0.5 }),
        }),
      );

      // Locking touch prevents dispatching further touch events
      await user.click(screen.getByRole("button", { name: "Touch on" }));
      expect(screen.getByRole("button", { name: "Enable touch" })).toBeVisible();
      fireEvent.pointerDown(surface, { button: 0, clientX: 120, clientY: 80, pointerId: 2 });
      expect(fetchMock).toHaveBeenCalledTimes(2);
    } finally {
      vi.unstubAllGlobals();
    }
  });

  it("serializes touch requests in strict FIFO order and coalesces queued move events", async () => {
    const resolvers: Array<(response: Response) => void> = [];
    const fetchMock = vi.fn(
      () =>
        new Promise<Response>((resolve) => {
          resolvers.push(resolve);
        }),
    );
    vi.stubGlobal("fetch", fetchMock);
    const nowSpy = vi.spyOn(Date, "now");
    let clock = 1000;
    nowSpy.mockImplementation(() => clock);

    try {
      const multiCamPrinter: Printer = {
        ...printer,
        printer_family: "moonraker",
        model: "Snapmaker U1",
        cameras: [
          {
            id: "cam-gui-uuid",
            name: "gui",
            aspect_ratio: "480:320",
            touch_supported: true,
          },
        ],
      };

      renderWithMessages(
        <PrinterInventory
          jobs={[]}
          onOpenReprint={() => {}}
          onSelectPrinter={() => {}}
          printers={[multiCamPrinter]}
          agents={[agent]}
          nowMs={0}
          selectedPrinterId={null}
          selectedTenant={tenant}
        />,
      );

      const user = userEvent.setup();
      await user.click(screen.getByRole("button", { name: "Click to load live view" }));
      const touchImg = screen.getByRole("img", { name: "gui" });
      fireEvent.load(touchImg);
      const surface = screen.getByRole("application", { name: "gui" });
      vi.spyOn(touchImg, "getBoundingClientRect").mockReturnValue({
        x: 0,
        y: 0,
        left: 0,
        top: 0,
        right: 480,
        bottom: 320,
        width: 480,
        height: 320,
        toJSON: () => ({}),
      });

      // Fire down, two moves, an unrelated secondary pointer up, and the primary pointer up
      // while the first request (down) is still in flight.
      fireEvent.pointerDown(surface, { button: 0, clientX: 48, clientY: 160, pointerId: 1 });
      clock += 60;
      fireEvent.pointerMove(surface, { clientX: 96, clientY: 160, pointerId: 1 });
      clock += 60;
      fireEvent.pointerMove(surface, { clientX: 384, clientY: 160, pointerId: 1 });
      fireEvent.pointerUp(surface, { button: 0, clientX: 0, clientY: 0, pointerId: 99 });
      fireEvent.pointerUp(surface, { button: 0, clientX: 384, clientY: 160, pointerId: 1 });

      // Only the first request (down) may be in flight; move & up must wait strictly in order.
      expect(fetchMock).toHaveBeenCalledTimes(1);
      expect(fetchMock).toHaveBeenNthCalledWith(
        1,
        "/api/tenants/tenant-1/printers/printer-1/cameras/cam-gui-uuid/touch",
        expect.objectContaining({
          body: JSON.stringify({ action: "down", x: 0.1, y: 0.5 }),
        }),
      );

      // Resolving down dispatches the coalesced latest move (0.8), skipping stale move (0.2).
      await act(async () => {
        resolvers.shift()?.(new Response(null, { status: 204 }));
      });
      await waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(2));
      expect(fetchMock).toHaveBeenNthCalledWith(
        2,
        "/api/tenants/tenant-1/printers/printer-1/cameras/cam-gui-uuid/touch",
        expect.objectContaining({
          body: JSON.stringify({ action: "move", x: 0.8, y: 0.5 }),
        }),
      );

      // Resolving move finally dispatches up.
      await act(async () => {
        resolvers.shift()?.(new Response(null, { status: 204 }));
      });
      await waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(3));
      expect(fetchMock).toHaveBeenNthCalledWith(
        3,
        "/api/tenants/tenant-1/printers/printer-1/cameras/cam-gui-uuid/touch",
        expect.objectContaining({
          body: JSON.stringify({ action: "up", x: 0.8, y: 0.5 }),
        }),
      );

      await act(async () => {
        resolvers.shift()?.(new Response(null, { status: 204 }));
      });
      expect(fetchMock).toHaveBeenCalledTimes(3);
    } finally {
      nowSpy.mockRestore();
      vi.unstubAllGlobals();
    }
  });

  it("retries camera streaming with visible retry status on network error and supports immediate retry, reload, and stop", () => {
    vi.useFakeTimers();

    try {
      renderWithMessages(
        <PrinterInventory
          jobs={[]}
          onOpenReprint={() => {}}
          onSelectPrinter={() => {}}
          printers={[printer]}
          agents={[agent]}
          nowMs={0}
          selectedPrinterId={null}
          selectedTenant={tenant}
        />,
      );

      // 1. Starts idle without mounting a video stream
      expect(document.querySelector("video")).toBeNull();
      expect(screen.getByText("Standby")).toBeVisible();

      // 2. Manual trigger starts connecting
      fireEvent.click(screen.getByRole("button", { name: "Click to load live view" }));
      expect(screen.getByText("Connecting...")).toBeVisible();
      const firstVideo = document.querySelector("video");
      expect(firstVideo).toHaveAttribute(
        "src",
        "/api/tenants/tenant-1/printers/printer-1/camera.mp4",
      );

      // 3. Stream error (e.g. ERR_HTTP2_PROTOCOL_ERROR) enters retrying state with 1/5 status and countdown
      fireEvent.error(firstVideo!);
      expect(document.querySelector("video")).toBeNull();
      expect(screen.getByText("Retrying (1/5)")).toBeVisible();
      expect(screen.getByText("Reconnecting in 1s")).toBeVisible();

      // 4. Countdown completion remounts video with cache-busting _attempt query param
      act(() => {
        vi.advanceTimersByTime(1000);
      });
      expect(screen.getByText("Attempting to reconnect...")).toBeVisible();
      const retriedVideo = document.querySelector("video");
      expect(retriedVideo).toHaveAttribute(
        "src",
        "/api/tenants/tenant-1/printers/printer-1/camera.mp4?_attempt=1",
      );

      // 5. Successful playback recovers to Live state
      fireEvent.playing(retriedVideo!);
      expect(screen.getByText("Live")).toBeVisible();

      // 6. Repeated errors exhaust 5 retries and enter failed state with Reconnect
      for (let attempt = 1; attempt <= 5; attempt += 1) {
        const activeVideo = document.querySelector("video");
        expect(activeVideo).not.toBeNull();
        fireEvent.error(activeVideo!);
        expect(screen.getByText(`Retrying (${attempt}/5)`)).toBeVisible();
        fireEvent.click(screen.getByRole("button", { name: "Retry now" }));
      }
      fireEvent.error(document.querySelector("video")!);
      expect(screen.getByText("Connection failed")).toBeVisible();
      expect(screen.getByRole("button", { name: "Reconnect" })).toBeVisible();

      // 7. Reconnect resets attempts and Close stream returns to Standby
      fireEvent.click(screen.getByRole("button", { name: "Reconnect" }));
      expect(screen.getByText("Connecting...")).toBeVisible();
      fireEvent.click(screen.getByRole("button", { name: "Close stream" }));
      expect(screen.getByText("Standby")).toBeVisible();
      expect(document.querySelector("video")).toBeNull();

      // 8. Camera dialog also shows retry state and recovers when retrying after error
      fireEvent.click(screen.getByRole("button", { name: "View camera" }));
      const dialog = screen.getByRole("dialog", { name: "Camera" });
      const dialogVideo = dialog.querySelector("video");
      expect(dialogVideo).toHaveAttribute(
        "src",
        "/api/tenants/tenant-1/printers/printer-1/camera.mp4",
      );
      fireEvent.ended(dialogVideo!);
      expect(within(dialog).getByText("Retrying (1/5)")).toBeVisible();
      fireEvent.click(within(dialog).getByRole("button", { name: "Retry now" }));
      const retriedDialogVideo = dialog.querySelector("video");
      expect(retriedDialogVideo).toHaveAttribute(
        "src",
        "/api/tenants/tenant-1/printers/printer-1/camera.mp4?_attempt=1",
      );
      fireEvent.playing(retriedDialogVideo!);
      expect(within(dialog).getByText("Live")).toBeVisible();
    } finally {
      vi.useRealTimers();
    }
  });
});
