"use client";

import { useCallback, useEffect, useReducer, useRef } from "react";

export const CAMERA_RETRY_BACKOFF_SECONDS = [1, 2, 4, 8, 15] as const;
export const MAX_CAMERA_RETRIES = CAMERA_RETRY_BACKOFF_SECONDS.length;

export type CameraStreamPhase =
  | "idle"
  | "connecting"
  | "live"
  | "retrying"
  | "failed";

export type CameraStreamState = {
  phase: CameraStreamPhase;
  epoch: number;
  attempt: number;
  secondsRemaining: number;
  reconnecting: boolean;
  errorMessage: string | null;
  hasStarted: boolean;
};

type StreamAction =
  | { type: "reset"; autoStart: boolean }
  | { type: "cameraSwitched" }
  | { type: "start" }
  | { type: "stop" }
  | { type: "reload" }
  | { type: "connected" }
  | { type: "error"; message: string | null }
  | { type: "tick" }
  | { type: "retryNow" };

function initialCameraStreamState(autoStart: boolean): CameraStreamState {
  return {
    phase: autoStart ? "connecting" : "idle",
    epoch: 0,
    attempt: 0,
    secondsRemaining: 0,
    reconnecting: false,
    errorMessage: null,
    hasStarted: autoStart,
  };
}

export function isCameraStreamTransportActive(
  state: CameraStreamState,
): boolean {
  return (
    state.phase === "connecting" ||
    state.phase === "live" ||
    (state.phase === "retrying" && state.reconnecting)
  );
}

function cameraStreamReducer(
  state: CameraStreamState,
  action: StreamAction,
): CameraStreamState {
  switch (action.type) {
    case "reset":
      return initialCameraStreamState(action.autoStart);
    case "cameraSwitched":
      if (state.phase === "idle") return state;
      return {
        ...state,
        phase: "connecting",
        epoch: state.epoch + 1,
        attempt: 0,
        secondsRemaining: 0,
        reconnecting: false,
        errorMessage: null,
        hasStarted: true,
      };
    case "start":
      return {
        ...state,
        phase: "connecting",
        epoch: state.hasStarted ? state.epoch + 1 : 0,
        attempt: 0,
        secondsRemaining: 0,
        reconnecting: false,
        errorMessage: null,
        hasStarted: true,
      };
    case "stop":
      return {
        ...state,
        phase: "idle",
        epoch: state.epoch + 1,
        attempt: 0,
        secondsRemaining: 0,
        reconnecting: false,
        errorMessage: null,
      };
    case "reload":
      return {
        ...state,
        phase: "connecting",
        epoch: state.epoch + 1,
        attempt: 0,
        secondsRemaining: 0,
        reconnecting: false,
        errorMessage: null,
        hasStarted: true,
      };
    case "connected":
      if (!isCameraStreamTransportActive(state)) return state;
      return {
        ...state,
        phase: "live",
        attempt: 0,
        secondsRemaining: 0,
        reconnecting: false,
        errorMessage: null,
      };
    case "error": {
      if (!isCameraStreamTransportActive(state)) return state;
      if (state.attempt >= MAX_CAMERA_RETRIES) {
        return {
          ...state,
          phase: "failed",
          attempt: MAX_CAMERA_RETRIES,
          secondsRemaining: 0,
          reconnecting: false,
          errorMessage: action.message ?? state.errorMessage,
        };
      }
      const nextAttempt = state.attempt + 1;
      const delay =
        CAMERA_RETRY_BACKOFF_SECONDS[nextAttempt - 1] ??
        CAMERA_RETRY_BACKOFF_SECONDS[CAMERA_RETRY_BACKOFF_SECONDS.length - 1];
      return {
        ...state,
        phase: "retrying",
        attempt: nextAttempt,
        secondsRemaining: delay,
        reconnecting: false,
        errorMessage: action.message,
      };
    }
    case "tick": {
      if (state.phase !== "retrying" || state.reconnecting) return state;
      const nextSeconds = state.secondsRemaining - 1;
      if (nextSeconds > 0) {
        return { ...state, secondsRemaining: nextSeconds };
      }
      return {
        ...state,
        secondsRemaining: 0,
        reconnecting: true,
        epoch: state.epoch + 1,
      };
    }
    case "retryNow":
      if (state.phase === "retrying") {
        return {
          ...state,
          secondsRemaining: 0,
          reconnecting: true,
          epoch: state.epoch + 1,
        };
      }
      return {
        ...state,
        phase: "connecting",
        epoch: state.epoch + 1,
        attempt: 0,
        secondsRemaining: 0,
        reconnecting: false,
        errorMessage: null,
        hasStarted: true,
      };
  }
}

export function useCameraStreamLifecycle({
  resetKey,
  cameraKey,
  autoStart,
}: {
  resetKey: string;
  cameraKey: string;
  autoStart: boolean;
}) {
  const [state, dispatch] = useReducer(
    cameraStreamReducer,
    autoStart,
    initialCameraStreamState,
  );
  const prevResetKeyRef = useRef(resetKey);
  const prevCameraKeyRef = useRef(cameraKey);

  useEffect(() => {
    if (prevResetKeyRef.current !== resetKey) {
      prevResetKeyRef.current = resetKey;
      prevCameraKeyRef.current = cameraKey;
      dispatch({ type: "reset", autoStart });
      return;
    }
    if (prevCameraKeyRef.current !== cameraKey) {
      prevCameraKeyRef.current = cameraKey;
      dispatch({ type: "cameraSwitched" });
    }
  }, [resetKey, cameraKey, autoStart]);

  useEffect(() => {
    if (
      state.phase !== "retrying" ||
      state.reconnecting ||
      state.secondsRemaining <= 0
    ) {
      return;
    }
    const timer = window.setTimeout(() => {
      dispatch({ type: "tick" });
    }, 1000);
    return () => window.clearTimeout(timer);
  }, [state.phase, state.reconnecting, state.secondsRemaining]);

  const start = useCallback(() => dispatch({ type: "start" }), []);
  const stop = useCallback(() => dispatch({ type: "stop" }), []);
  const reload = useCallback(() => dispatch({ type: "reload" }), []);
  const retryNow = useCallback(() => dispatch({ type: "retryNow" }), []);
  const handleConnected = useCallback(
    () => dispatch({ type: "connected" }),
    [],
  );
  const handleStreamError = useCallback(
    (message?: string | null) =>
      dispatch({ type: "error", message: message ?? null }),
    [],
  );

  return {
    state,
    isTransportActive: isCameraStreamTransportActive(state),
    start,
    stop,
    reload,
    retryNow,
    handleConnected,
    handleStreamError,
  };
}
