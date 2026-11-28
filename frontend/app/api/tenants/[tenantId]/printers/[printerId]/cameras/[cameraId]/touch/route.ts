import { hubProxy } from "@/app/hub-proxy";

export const dynamic = "force-dynamic";

export const POST = hubProxy<{
  tenantId: string;
  printerId: string;
  cameraId: string;
}>({
  method: "POST",
  path: "/printers/{printerId}/cameras/{cameraId}/touch",
  freeformParams: ["cameraId"],
  body: "stream",
  contentType: "json",
});
