import { apiHeaders } from "./api-auth";
import { apiIdSegment, invalidApiIdResponse, isApiId } from "./api-path";
import { rejectCrossOriginMutation } from "./request-security";

const apiUrl = process.env.APP_API_URL ?? "http://localhost:8080";

export type HubProxyConfig = {
  method: "GET" | "POST" | "DELETE";
  // Path suffix after /api/v1/tenants/{tenantId}, e.g. "/jobs/{jobId}/reprint".
  path: string;
  // Declared query string appended to the upstream URL, e.g. "limit=20".
  query?: string;
  // Allowlisted query parameters forwarded from the incoming request URL.
  forwardQuery?: readonly string[];
  // Path parameter names that accept arbitrary non-traversal identifiers (e.g. dynamic camera IDs).
  freeformParams?: readonly string[];
  body?: "stream";
  // With body: "stream": forward the request's content-type or force JSON.
  contentType?: "forward" | "json";
  // Response content-type when the upstream omits it.
  contentTypeFallback?: string;
};

function isSafePathSegment(value: string): boolean {
  const trimmed = value.trim();
  return (
    trimmed.length > 0 &&
    trimmed.length <= 256 &&
    trimmed !== "." &&
    trimmed !== ".." &&
    !/[/\\\0\r\n]/.test(trimmed)
  );
}

export function hubProxy<P extends Record<string, string>>(
  config: HubProxyConfig,
): (request: Request, context: { params: Promise<P> }) => Promise<Response> {
  const templateParams = [...config.path.matchAll(/\{(\w+)\}/g)].map(
    (match) => match[1],
  );
  const freeform = new Set(config.freeformParams ?? []);

  return async (request, context) => {
    if (config.method !== "GET") {
      const rejected = rejectCrossOriginMutation(request);
      if (rejected) return rejected;
    }

    const params = await context.params;
    if (!isApiId(params.tenantId)) {
      return invalidApiIdResponse();
    }
    const encoded: Record<string, string> = {};
    for (const name of templateParams) {
      const value = params[name];
      if (!value) {
        return invalidApiIdResponse();
      }
      if (freeform.has(name)) {
        if (!isSafePathSegment(value)) {
          return invalidApiIdResponse();
        }
        encoded[name] = encodeURIComponent(value);
      } else {
        if (!isApiId(value)) {
          return invalidApiIdResponse();
        }
        encoded[name] = apiIdSegment(value, name);
      }
    }
    const path = config.path.replace(
      /\{(\w+)\}/g,
      (_, name: string) => encoded[name],
    );
    const search = new URLSearchParams(config.query ?? "");
    if (config.forwardQuery?.length) {
      const incoming = new URL(request.url).searchParams;
      for (const key of config.forwardQuery) {
        const value = incoming.get(key);
        if (value !== null && value.trim().length > 0) {
          search.set(key, value);
        }
      }
    }
    const queryString = search.toString();
    const upstreamUrl = `${apiUrl}/api/v1/tenants/${apiIdSegment(params.tenantId, "tenant_id")}${path}${queryString ? `?${queryString}` : ""}`;

    const headers = new Headers(await apiHeaders());
    const init: RequestInit & { duplex?: "half" } = {
      method: config.method,
      cache: "no-store",
      headers,
    };
    if (config.body === "stream") {
      if (config.contentType === "json") {
        headers.set("content-type", "application/json");
      } else {
        const contentType = request.headers.get("content-type");
        if (contentType) {
          headers.set("content-type", contentType);
        }
      }
      init.body = request.body;
      init.duplex = "half";
    } else {
      init.signal = request.signal;
    }

    const upstream = await fetch(upstreamUrl, init as RequestInit);
    const responseHeaders = new Headers({ "cache-control": "no-store" });
    const contentType =
      upstream.headers.get("content-type") ?? config.contentTypeFallback;
    if (contentType) {
      responseHeaders.set("content-type", contentType);
    }
    const body =
      upstream.status === 204 || upstream.status === 205 || upstream.status === 304
        ? null
        : upstream.body;
    return new Response(body, {
      status: upstream.status,
      statusText: upstream.statusText,
      headers: responseHeaders,
    });
  };
}
