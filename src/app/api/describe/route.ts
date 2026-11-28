import { NextResponse } from "next/server";

/**
 * Optional cloud multimodal description.
 * Without OPENAI_API_KEY the client uses on-device COCO-SSD instead.
 */
export async function POST(request: Request) {
  const apiKey = process.env.OPENAI_API_KEY;
  if (!apiKey) {
    return NextResponse.json(
      {
        ok: false,
        error: "key not set",
        message:
          "OpenAI key is not set. Use on-device object detection for scene descriptions.",
      },
      { status: 200 },
    );
  }

  try {
    const body = await request.json();
    const imageBase64 = body?.image as string | undefined;
    const question =
      (body?.question as string | undefined) ||
      "Describe the surroundings briefly for a blind user. Mention left, centre, right. Be cautious about uncertainty.";

    if (!imageBase64) {
      return NextResponse.json(
        { ok: false, error: "missing_image", message: "No image provided." },
        { status: 400 },
      );
    }

    const response = await fetch("https://api.openai.com/v1/chat/completions", {
      method: "POST",
      headers: {
        Authorization: `Bearer ${apiKey}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        model: process.env.OPENAI_VISION_MODEL || "gpt-4o-mini",
        messages: [
          {
            role: "system",
            content:
              "You are OneVoice, an assistive vision guide. Be concise, cautious, never claim a path is clear, and never identify people by name.",
          },
          {
            role: "user",
            content: [
              { type: "text", text: question },
              {
                type: "image_url",
                image_url: { url: imageBase64 },
              },
            ],
          },
        ],
        max_tokens: 180,
      }),
    });

    if (!response.ok) {
      return NextResponse.json(
        {
          ok: false,
          error: "openai_failed",
          message: "Cloud description failed. Falling back to on-device detection.",
        },
        { status: 200 },
      );
    }

    const data = await response.json();
    const spoken =
      data?.choices?.[0]?.message?.content?.trim() ||
      "I could not form a description.";

    return NextResponse.json({ ok: true, spoken });
  } catch {
    return NextResponse.json(
      {
        ok: false,
        error: "describe_error",
        message: "Cloud description unavailable. Falling back to on-device detection.",
      },
      { status: 200 },
    );
  }
}
