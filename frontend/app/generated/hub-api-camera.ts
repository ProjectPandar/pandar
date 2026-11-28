// Generated from contracts/hub-client.openapi.json. Do not edit.

export type PrinterCamera = {
  id: string;
  name: string;
  aspect_ratio?: string | null;
  touch_supported: boolean;
};

export type PrinterCamerasResponse = {
  cameras: Array<PrinterCamera>;
};

export type CameraTouchAction = "down" | "move" | "up";

export type CameraTouchRequest = {
  action: CameraTouchAction;
  x: number;
  y: number;
};
