import { env, exports } from "cloudflare:workers";
import { describe, expect, it, vi } from "vitest";
import worker from "../src/index";

const auth = { Authorization: "Bearer test-token" };

function post(path: string, body: unknown, headers: Record<string, string> = auth) {
  return exports.default.fetch(`https://verba.test${path}`, {
    method: "POST",
    headers: { "Content-Type": "application/json", ...headers },
    body: typeof body === "string" ? body : JSON.stringify(body),
  });
}

describe("existing routes", () => {
  it("rejects a missing or wrong app token", async () => {
    expect((await post("/", { text: "hi", target: "French" }, {})).status).toBe(401);
    const wrong = await post("/", { text: "hi", target: "French" }, { Authorization: "Bearer nope-token" });
    expect(wrong.status).toBe(401);
    expect(await wrong.json()).toEqual({ error: "unauthorized" });
  });

  it("rejects the wrong method", async () => {
    const res = await exports.default.fetch("https://verba.test/", { headers: auth });
    expect(res.status).toBe(405);
  });

  it("validates translate bodies before calling the model", async () => {
    expect((await post("/", "not json")).status).toBe(400);
    expect((await post("/", { text: "hi", target: "Fr3nch!" })).status).toBe(400);
    expect((await post("/", { text: "x".repeat(10_001), target: "French" })).status).toBe(413);
  });

  it("validates tts bodies before calling xAI", async () => {
    expect((await post("/tts", { text: "hi", voice: "Eve!" })).status).toBe(400);
    expect((await post("/tts", { text: "hi", voice: "eve", speed: 3 })).status).toBe(400);
    expect((await post("/tts", { text: "x".repeat(5_001), voice: "eve" })).status).toBe(413);
  });

  it("answers unknown paths with 404", async () => {
    expect((await post("/nope", {})).status).toBe(404);
  });
});

describe("translation transport", () => {
  function translate(accept: string, signal?: AbortSignal) {
    return worker.fetch(new Request("https://verba.test/", {
      method: "POST",
      signal,
      headers: { ...auth, Accept: accept },
      body: JSON.stringify({ text: "Hello", target: "Spanish" }),
    }), env);
  }

  it("relays SSE without waiting for the upstream body to close", async () => {
    const { readable, writable } = new TransformStream();
    const writer = writable.getWriter();
    const upstream = vi.spyOn(globalThis, "fetch").mockResolvedValue(new Response(readable));
    try {
      const client = new AbortController();
      const response = await translate("text/event-stream", client.signal);
      const init = upstream.mock.calls[0][1]!;
      expect(JSON.parse(String(init.body))).toMatchObject({ stream: true });
      expect(response.headers.get("Content-Type")).toContain("text/event-stream");
      const reader = response.body!.getReader();
      const event = 'data: {"choices":[{"delta":{"content":"Hola"}}]}\n\n';
      const [first] = await Promise.all([reader.read(), writer.write(new TextEncoder().encode(event))]);
      expect(new TextDecoder().decode(first.value)).toBe(event);
      client.abort();
      expect(init.signal?.aborted).toBe(true);
      await writer.close();
    } finally {
      upstream.mockRestore();
    }
  });

  it("keeps the existing JSON response for installed clients", async () => {
    const upstream = vi.spyOn(globalThis, "fetch").mockResolvedValue(
      Response.json({ choices: [{ message: { content: " Hola " } }] }),
    );
    try {
      const response = await translate("*/*");
      expect(JSON.parse(String(upstream.mock.calls[0][1]!.body)).stream).toBe(false);
      expect(await response.json()).toEqual({ translation: "Hola" });
    } finally {
      upstream.mockRestore();
    }
  });
});
