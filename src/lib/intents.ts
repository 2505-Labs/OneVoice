import type { Intent, IntentKind } from "./types";

const OBJECT_ALIASES: Record<string, string[]> = {
  bottle: ["bottle", "water bottle", "drink"],
  cup: ["cup", "mug"],
  phone: ["phone", "mobile", "cellphone"],
  book: ["book"],
  backpack: ["backpack", "bag"],
  handbag: ["handbag", "purse", "wallet"],
  keys: ["key", "keys"],
  person: ["person", "people", "someone"],
  chair: ["chair", "seat"],
  couch: ["couch", "sofa"],
  table: ["table", "desk"],
  door: ["door", "doorway"],
  laptop: ["laptop", "computer"],
  keyboard: ["keyboard"],
  mouse: ["mouse"],
  remote: ["remote"],
  tv: ["tv", "television"],
  clock: ["clock"],
  scissors: ["scissors"],
  toothbrush: ["toothbrush"],
};

type Rule = {
  kind: IntentKind;
  patterns: RegExp[];
  extractTarget?: boolean;
};

const RULES: Rule[] = [
  { kind: "stop", patterns: [/\b(stop|cancel|quit|enough)\b/i] },
  { kind: "repeat", patterns: [/\b(repeat|say that again|again)\b/i] },
  { kind: "slower", patterns: [/\b(slower|slow down|speak slowly)\b/i] },
  {
    kind: "help",
    patterns: [/\b(help|what can you do|commands|capabilities)\b/i],
  },
  {
    kind: "read_text",
    patterns: [
      /\b(read|ocr)\b.*\b(sign|board|text|label|menu|display|number)\b/i,
      /\bread (this|that|the)\b/i,
      /\bwhat does (this|that|the) (sign|board|text) say\b/i,
    ],
  },
  {
    kind: "find_object",
    patterns: [
      /\b(find|locate|where(?:'s| is)|look for)\b/i,
      /\bfind my\b/i,
    ],
    extractTarget: true,
  },
  {
    kind: "obstacle",
    patterns: [
      /\b(obstacle|hazard|anything in (my |the )?way|is (the )?path clear)\b/i,
      /\bwatch (out|for)\b/i,
    ],
  },
  {
    kind: "people",
    patterns: [
      /\b(anyone|somebody|someone|people)\b.*\b(near|around|ahead|here)\b/i,
      /\bis there (a )?person\b/i,
    ],
  },
  {
    kind: "navigate",
    patterns: [
      /\b(take me|navigate|guide me|directions?|how do i (get|go)|route)\b/i,
      /\b(go to|walk to|find the way to)\b/i,
    ],
    extractTarget: true,
  },
  {
    kind: "describe",
    patterns: [
      /\b(describe|what('?s| is) (around|in front|near|here)|look around|scene|surroundings|room)\b/i,
      /\bwhat (can|do) you see\b/i,
      /\bwhat is in front of me\b/i,
    ],
  },
];

function extractObjectTarget(text: string): string | undefined {
  const lower = text.toLowerCase();
  for (const [canonical, aliases] of Object.entries(OBJECT_ALIASES)) {
    for (const alias of aliases) {
      if (lower.includes(alias)) return canonical;
    }
  }

  const findMatch = lower.match(
    /\b(?:find|locate|where(?:'s| is)|look for)(?:\s+my)?\s+([a-z][a-z\s]{1,40})(?:\?|$)/i,
  );
  if (findMatch?.[1]) {
    return findMatch[1].trim().replace(/\b(please|now|for me)\b/gi, "").trim();
  }
  return undefined;
}

function extractDestination(text: string): string | undefined {
  const match = text.match(
    /\b(?:take me to|navigate to|guide me to|go to|walk to|directions? to|route to)\s+(.+)$/i,
  );
  if (match?.[1]) {
    return match[1]
      .replace(/[.?!,]+$/g, "")
      .replace(/\bplease\b/gi, "")
      .trim();
  }
  return undefined;
}

export function parseIntent(raw: string): Intent {
  const text = raw.trim();
  if (!text) {
    return { kind: "unknown", raw, confidence: 0 };
  }

  for (const rule of RULES) {
    if (rule.patterns.some((p) => p.test(text))) {
      let target: string | undefined;
      if (rule.kind === "find_object") target = extractObjectTarget(text);
      if (rule.kind === "navigate") target = extractDestination(text);
      return {
        kind: rule.kind,
        raw: text,
        target,
        confidence: 0.85,
      };
    }
  }

  return { kind: "unknown", raw: text, confidence: 0.2 };
}

export function helpMessage(): string {
  return (
    "You can say: describe what's around me; read this sign; find my bottle; " +
    "is there an obstacle; is anyone nearby; or take me to reception. " +
    "Say stop, repeat, or slower anytime."
  );
}

export { OBJECT_ALIASES };
