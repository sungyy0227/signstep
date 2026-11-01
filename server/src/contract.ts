import { ApiError } from "./errors";
import { MISSIONS, MISSION_VERSION } from "./missions";
import { INTERPRET_VERSION, LANGUAGES, type Language } from "./interpret";
export interface Submission {
  missionId: string;
  missionVersion: string;
  attemptId: string;
  photo: Uint8Array;
  payloadHash: string;
}
const MAX_BODY = 3 * 1024 * 1024;
export async function boundedBody(
  request: Request | Response,
  limit: number,
): Promise<Uint8Array> {
  if (Number(request.headers.get("content-length")) > limit)
    throw new ApiError(413, "IMAGE_TOO_LARGE");
  if (!request.body) throw new ApiError(400, "INVALID_REQUEST");
  const reader = request.body.getReader();
  const chunks: Uint8Array[] = [];
  let total = 0;
  try {
    while (true) {
      const { done, value } = await reader.read();
      if (done) break;
      total += value.length;
      if (total > limit) {
        await reader.cancel();
        throw new ApiError(413, "IMAGE_TOO_LARGE");
      }
      chunks.push(value);
    }
  } finally {
    reader.releaseLock();
  }
  const result = new Uint8Array(total);
  let offset = 0;
  for (const chunk of chunks) {
    result.set(chunk, offset);
    offset += chunk.length;
  }
  return result;
}
// Structural JPEG validation: baseline frame, dimensions, segments, complete scan/EOI.
// Entropy decoding remains the image provider's job; metadata is not accepted.
export function validateJpeg(b: Uint8Array): void {
  const bad = () => {
    throw new ApiError(415, "UNSUPPORTED_IMAGE");
  };
  if (b.length < 4 || b[0] !== 255 || b[1] !== 216) bad();
  let p = 2,
    frame = false,
    scan = false;
  while (p < b.length) {
    if (b[p++] !== 255) bad();
    while (b[p] === 255) p++;
    const marker = b[p++];
    if (marker === 217) {
      if (!frame || !scan || p !== b.length) bad();
      return;
    }
    if (marker === 216 || marker === 0 || (marker >= 208 && marker <= 215))
      bad();
    if (p + 2 > b.length) bad();
    const len = (b[p] << 8) | b[p + 1];
    if (len < 2 || p + len > b.length) bad();
    if ((marker >= 225 && marker <= 239) || marker === 254) bad();
    if (marker >= 192 && marker <= 207 && ![196, 200, 204].includes(marker)) {
      if (marker !== 192 || frame || len < 11 || b[p + 2] !== 8) bad();
      const h = (b[p + 3] << 8) | b[p + 4],
        w = (b[p + 5] << 8) | b[p + 6],
        components = b[p + 7];
      if (![1, 3].includes(components) || len !== 8 + 3 * components) bad();
      if (w < 280 || h < 280 || w > 1280 || h > 1280)
        throw new ApiError(422, "INVALID_IMAGE_DIMENSIONS");
      frame = true;
    }
    if (marker === 218) {
      if (!frame || scan || len < 6 || len !== 6 + 2 * b[p + 2]) bad();
      scan = true;
      p += len;
      while (p < b.length) {
        if (b[p] !== 255) {
          p++;
          continue;
        }
        const next = b[p + 1];
        if (next === 0 || (next >= 208 && next <= 215)) {
          p += 2;
          continue;
        }
        break;
      }
    } else p += len;
  }
  bad();
}
const UUID =
  /^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i;
// Exactly these multipart fields, each once; anything else (labels, rules, prompts) is rejected.
async function readForm(request: Request, keys: string[]): Promise<FormData> {
  if (
    !/^multipart\/form-data\s*;/i.test(
      request.headers.get("content-type") ?? "",
    )
  )
    throw new ApiError(400, "INVALID_REQUEST");
  const bytes = await boundedBody(request, MAX_BODY);
  let form: FormData;
  try {
    form = await new Response(bytes, {
      headers: { "Content-Type": request.headers.get("content-type")! },
    }).formData();
  } catch {
    throw new ApiError(400, "INVALID_REQUEST");
  }
  if (
    [...form.keys()].some((k) => !keys.includes(k)) ||
    keys.some((k) => form.getAll(k).length !== 1)
  )
    throw new ApiError(400, "INVALID_REQUEST");
  return form;
}
async function readPhoto(file: File): Promise<Uint8Array> {
  if (file.size > 2 * 1024 * 1024) throw new ApiError(413, "IMAGE_TOO_LARGE");
  if (file.type !== "image/jpeg") throw new ApiError(415, "UNSUPPORTED_IMAGE");
  const photo = new Uint8Array(await file.arrayBuffer());
  validateJpeg(photo);
  return photo;
}
async function hashWith(prefix: string[], photo: Uint8Array): Promise<string> {
  const head = new TextEncoder().encode(JSON.stringify(prefix));
  const input = new Uint8Array(head.length + photo.length);
  input.set(head);
  input.set(photo, head.length);
  return Array.from(
    new Uint8Array(await crypto.subtle.digest("SHA-256", input)),
    (b) => b.toString(16).padStart(2, "0"),
  ).join("");
}
export async function parseSubmission(request: Request): Promise<Submission> {
  const form = await readForm(request, [
    "missionId",
    "missionVersion",
    "attemptId",
    "photo",
  ]);
  const missionId = form.get("missionId"),
    missionVersion = form.get("missionVersion"),
    attemptId = form.get("attemptId"),
    file = form.get("photo");
  if (
    typeof missionId !== "string" ||
    typeof missionVersion !== "string" ||
    typeof attemptId !== "string" ||
    !(file instanceof File) ||
    !UUID.test(attemptId)
  )
    throw new ApiError(400, "INVALID_REQUEST");
  if (!Object.hasOwn(MISSIONS, missionId))
    throw new ApiError(404, "UNKNOWN_MISSION");
  if (missionVersion !== MISSION_VERSION)
    throw new ApiError(409, "MISSION_VERSION_MISMATCH");
  const photo = await readPhoto(file);
  return {
    missionId,
    missionVersion,
    attemptId: attemptId.toLowerCase(),
    photo,
    payloadHash: await hashWith([missionId, missionVersion], photo),
  };
}
export interface InterpretSubmission {
  interpretVersion: string;
  language: Language;
  requestId: string;
  photo: Uint8Array;
  payloadHash: string;
}
export async function parseInterpretRequest(
  request: Request,
): Promise<InterpretSubmission> {
  const form = await readForm(request, [
    "interpretVersion",
    "language",
    "requestId",
    "photo",
  ]);
  const interpretVersion = form.get("interpretVersion"),
    language = form.get("language"),
    requestId = form.get("requestId"),
    file = form.get("photo");
  if (
    typeof interpretVersion !== "string" ||
    typeof language !== "string" ||
    !LANGUAGES.includes(language as Language) ||
    typeof requestId !== "string" ||
    !(file instanceof File) ||
    !UUID.test(requestId)
  )
    throw new ApiError(400, "INVALID_REQUEST");
  if (interpretVersion !== INTERPRET_VERSION)
    throw new ApiError(409, "INTERPRET_VERSION_MISMATCH");
  const photo = await readPhoto(file);
  return {
    interpretVersion,
    language: language as Language,
    requestId: requestId.toLowerCase(),
    photo,
    // The language is part of the request: the same ID in another language is a conflict, not a cached answer.
    payloadHash: await hashWith(["interpret", interpretVersion, language], photo),
  };
}

export async function creditOwner(
  request: Request,
  sub: string,
): Promise<string> {
  const installation = request.headers.get("X-Installation-Id") ?? "";
  if (
    !/^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(
      installation,
    )
  )
    throw new ApiError(400, "INSTALLATION_REQUIRED");
  const bytes = new TextEncoder().encode(
    sub + ":" + installation.toLowerCase(),
  );
  return Array.from(
    new Uint8Array(await crypto.subtle.digest("SHA-256", bytes)),
    (b) => b.toString(16).padStart(2, "0"),
  )
    .join("")
    .slice(0, 32);
}
