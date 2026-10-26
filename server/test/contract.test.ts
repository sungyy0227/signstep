import { it, expect } from "vitest";
import { parseSubmission } from "../src/contract";
import { submission, jpeg, id } from "./helpers";
it("accepts normalized submission and stable hash", async () => {
  const a = await parseSubmission(submission());
  const b = await parseSubmission(submission());
  expect(a.attemptId).toBe(id);
  expect(a.payloadHash).toMatch(/^[a-f0-9]{64}$/);
  expect(a.payloadHash).toBe(b.payloadHash);
});
it.each([
  [{ missionId: "invented" }, "UNKNOWN_MISSION"],
  [{ missionVersion: "v0" }, "MISSION_VERSION_MISMATCH"],
  [{ threshold: "0" }, "INVALID_REQUEST"],
  [{ attemptId: "bad" }, "INVALID_REQUEST"],
])("rejects fields %j", async (fields, error) => {
  await expect(parseSubmission(submission(fields))).rejects.toThrow(error);
});
it.each([
  [new Uint8Array(2 * 1024 * 1024 + 1), "IMAGE_TOO_LARGE"],
  [new Uint8Array([1, 2, 3]), "UNSUPPORTED_IMAGE"],
  [jpeg(279, 480), "INVALID_IMAGE_DIMENSIONS"],
  [jpeg(1281, 480), "INVALID_IMAGE_DIMENSIONS"],
  [jpeg().slice(0, -2), "UNSUPPORTED_IMAGE"],
  [
    new Uint8Array([
      255,
      216,
      255,
      225,
      0,
      8,
      69,
      120,
      105,
      102,
      0,
      0,
      ...jpeg().slice(2),
    ]),
    "UNSUPPORTED_IMAGE",
  ],
])("rejects malformed image %#", async (photo, error) => {
  await expect(parseSubmission(submission({}, photo))).rejects.toThrow(error);
});
it("bounds streamed body without content length", async () => {
  const r = new Request("https://test", {
    method: "POST",
    body: new ReadableStream({
      start(c) {
        c.enqueue(new Uint8Array(3 * 1024 * 1024 + 1));
        c.close();
      },
    }),
    headers: { "Content-Type": "multipart/form-data; boundary=x" },
  });
  await expect(parseSubmission(r)).rejects.toThrow("IMAGE_TOO_LARGE");
});
it("rejects duplicate fields", async () => {
  const f = await submission().formData();
  f.append("missionId", "cafe");
  await expect(
    parseSubmission(new Request("https://test", { method: "POST", body: f })),
  ).rejects.toThrow("INVALID_REQUEST");
});
