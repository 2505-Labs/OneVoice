import { NextResponse } from "next/server";

export async function GET() {
  const wispr = Boolean(process.env.WISPR_FLOW_API_KEY);
  const openai = Boolean(process.env.OPENAI_API_KEY);

  return NextResponse.json({
    ok: true,
    keys: {
      wispr,
      openai,
      wisprMessage: wispr
        ? "Wispr Flow key is set"
        : "key not set — using browser speech recognition",
      openaiMessage: openai
        ? "OpenAI key is set"
        : "key not set — using on-device object detection for scene descriptions",
    },
  });
}
