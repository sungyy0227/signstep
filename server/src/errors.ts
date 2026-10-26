export class ApiError extends Error {
  constructor(
    public status: number,
    public code: string,
    public retryable = false,
    public retryAfter?: number,
  ) {
    super(code);
  }
}
export interface Receipt {
  status: number;
  body: unknown;
  retryAfter?: number;
}
export function failure(error: unknown): Receipt {
  const e =
    error instanceof ApiError
      ? error
      : new ApiError(503, "SERVICE_UNAVAILABLE", true);
  return {
    status: e.status,
    body: { error: { code: e.code, retryable: e.retryable } },
    ...(e.retryAfter ? { retryAfter: e.retryAfter } : {}),
  };
}
export function respond(receipt: Receipt, source?: string): Response {
  const headers: Record<string, string> = {
    "Cache-Control": "no-store",
    "X-Content-Type-Options": "nosniff",
  };
  if (receipt.retryAfter) headers["Retry-After"] = String(receipt.retryAfter);
  if (source) headers["X-Result-Source"] = source;
  return Response.json(receipt.body, { status: receipt.status, headers });
}
