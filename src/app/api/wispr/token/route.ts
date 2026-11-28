import { NextResponse } from "next/server";

/**
 * Optional Wispr Flow client-token endpoint.
 * Without WISPR_FLOW_API_KEY the app still runs using Web Speech API.
 */
export async function POST() {
  const apiKey = process.env.WISPR_FLOW_API_KEY;
  if (!apiKey) {
    return NextResponse.json(
      {
        ok: false,
        error: "key not set",
        message:
          "Wispr Flow API key is not set. OneVoice continues with browser speech recognition.",
      },
      { status: 200 },
    );
  }

  try {
    const response = await fetch(
      "https://platform-api.wisprflow.ai/api/v1/auth/generate_access_token",
      {
        method: "POST",
        headers: {
          Authorization: `Bearer ${apiKey}`,
          "Content-Type": "application/json",
        },
        body: JSON.stringify({
          client_id: "onevoice-hackathon",
          duration_seconds: 3600,
          metadata: { app: "OneVoice" },
        }),
      },
    );

    if (!response.ok) {
      const detail = await response.text();
      return NextResponse.json(
        {
          ok: false,
          error: "wispr_token_failed",
          message: "Could not create Wispr Flow token. Falling back to browser speech.",
          detail: detail.slice(0, 300),
        },
        { status: 200 },
      );
    }

    const data = await response.json();
    return NextResponse.json({ ok: true, token: data });
  } catch {
    return NextResponse.json(
      {
        ok: false,
        error: "wispr_unreachable",
        message: "Wispr Flow is unreachable. Falling back to browser speech.",
      },
      { status: 200 },
    );
  }
}
