import express from "express";
import rateLimit from "express-rate-limit";

const app = express();
app.disable("x-powered-by");
app.use(express.json({ limit: "16kb" }));

const apiKey = process.env.GROQ_API_KEY;
const model = process.env.GROQ_MODEL || "llama-3.3-70b-versatile";
const port = Number(process.env.PORT || 8787);

const chatLimiter = rateLimit({
  windowMs: 60 * 1000,
  limit: 20,
  standardHeaders: "draft-7",
  legacyHeaders: false,
  message: { error: "Too many requests. Please wait a minute and try again." }
});

app.get("/health", (_req, res) => {
  res.json({ status: "ok", service: "vlas-backend" });
});

app.post("/chat", chatLimiter, async (req, res) => {
  if (!apiKey) return res.status(503).json({ error: "Backend AI credentials are not configured." });
  const message = typeof req.body?.message === "string" ? req.body.message.trim() : "";
  if (!message || message.length > 4000) {
    return res.status(400).json({ error: "message must contain 1 to 4000 characters." });
  }

  try {
    const upstream = await fetch("https://api.groq.com/openai/v1/chat/completions", {
      method: "POST",
      headers: {
        "Authorization": `Bearer ${apiKey}`,
        "Content-Type": "application/json"
      },
      body: JSON.stringify({
        model,
        messages: [
          { role: "system", content: "You are VLAS, a helpful, precise Android AI assistant. Be clear, safe, and concise." },
          { role: "user", content: message }
        ],
        temperature: 0.7,
        max_tokens: 900
      }),
      signal: AbortSignal.timeout(55000)
    });

    const data = await upstream.json().catch(() => ({}));
    if (!upstream.ok) {
      console.error("Groq request failed:", upstream.status, data?.error?.message || "unknown error");
      return res.status(502).json({ error: "The AI provider request failed. Check backend logs." });
    }
    const reply = data?.choices?.[0]?.message?.content;
    if (typeof reply !== "string" || !reply.trim()) {
      return res.status(502).json({ error: "The AI provider returned no response." });
    }
    return res.json({ reply: reply.trim() });
  } catch (error) {
    console.error("Chat request failed:", error?.message || error);
    return res.status(502).json({ error: "Unable to reach the AI provider." });
  }
});

app.listen(port, "0.0.0.0", () => {
  console.log(`VLAS backend listening on port ${port}`);
});
