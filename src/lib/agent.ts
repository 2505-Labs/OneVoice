import { detectObjects, filterByLabel, possiblePathObstacles } from "./detect";
import { helpMessage, parseIntent } from "./intents";
import {
  findDestination,
  navigationIntro,
  nextNavigationStep,
} from "./navigation";
import { captureFrame, readTextFromCanvas } from "./ocr";
import { positionPhrase, summarizePositions } from "./position";
import type { AgentResult, DetectedObject, Intent } from "./types";

export type AgentContext = {
  video: HTMLVideoElement | null;
  cameraOn: boolean;
  lastSpoken: string;
  navDestinationId: string | null;
  navStepIndex: number;
  setNavState: (destinationId: string | null, stepIndex: number) => void;
};

async function requireCamera(
  ctx: AgentContext,
): Promise<{ ok: true; video: HTMLVideoElement } | { ok: false; result: AgentResult }> {
  if (!ctx.cameraOn || !ctx.video || !ctx.video.videoWidth) {
    return {
      ok: false,
      result: {
        spoken:
          "Camera assistance is off. Please turn on the camera, point it outward, and ask again.",
        status: "needs_camera",
      },
    };
  }
  return { ok: true, video: ctx.video };
}

async function describeScene(video: HTMLVideoElement): Promise<AgentResult> {
  const detections = await detectObjects(video);
  if (detections.length === 0) {
    return {
      spoken:
        "I cannot clearly identify recognisable objects in this view. Try moving the camera slowly, or ask me to read a sign.",
      status: "uncertain",
      detections,
    };
  }

  const concise = summarizePositions(detections, 4);
  return {
    spoken: `${concise} I may miss glass, holes, or low obstacles.`,
    status: "ok",
    detections,
  };
}

async function readSign(video: HTMLVideoElement): Promise<AgentResult> {
  const canvas = captureFrame(video);
  if (!canvas) {
    return {
      spoken: "I could not capture a clear frame. Please steady the phone and try again.",
      status: "error",
    };
  }

  const { text, confidence } = await readTextFromCanvas(canvas);
  if (!text || confidence < 35) {
    return {
      spoken:
        "I couldn't read that clearly. Please move closer, steady the camera, or change the angle.",
      status: "uncertain",
      text,
    };
  }

  const uncertain = confidence < 65;
  return {
    spoken: uncertain
      ? `The text appears to say: ${text}. The reading is uncertain — please verify important details.`
      : `The text appears to say: ${text}.`,
    status: uncertain ? "uncertain" : "ok",
    text,
  };
}

async function findObject(
  video: HTMLVideoElement,
  target?: string,
): Promise<AgentResult> {
  if (!target) {
    return {
      spoken: "What would you like me to find? For example, say find my bottle.",
      status: "uncertain",
    };
  }

  const detections = await detectObjects(video);
  const matches = filterByLabel(detections, target);

  // COCO has no "keys" — be honest
  if (target === "keys" && matches.length === 0) {
    return {
      spoken:
        "I may not reliably detect keys with the current on-device model. Try scanning slowly, or ask me to describe what's around you.",
      status: "uncertain",
      detections,
    };
  }

  if (matches.length === 0) {
    return {
      spoken: `I may not have found a ${target} in this view. Keep scanning slowly and ask again.`,
      status: "uncertain",
      detections,
    };
  }

  const best = matches[0];
  return {
    spoken: `I can see what looks like a ${best.label} ${positionPhrase(best.position)}. Please move closer to confirm.`,
    status: best.score > 0.6 ? "ok" : "uncertain",
    detections: matches,
  };
}

async function checkObstacles(video: HTMLVideoElement): Promise<AgentResult> {
  const detections = await detectObjects(video);
  const height = video.videoHeight || 480;
  const obstacles = possiblePathObstacles(detections, height);

  if (obstacles.length === 0) {
    return {
      spoken:
        "I do not see an obvious object in the lower centre of the camera view, but that does not mean the path is clear. Please continue using your cane or guide and check your surroundings.",
      status: "uncertain",
      detections,
    };
  }

  const first = obstacles[0];
  return {
    spoken: `There may be a ${first.label} ${positionPhrase(first.position)}. Please stop and check your surroundings. This is an aid, not a safety guarantee.`,
    status: "ok",
    detections: obstacles,
  };
}

async function checkPeople(video: HTMLVideoElement): Promise<AgentResult> {
  const detections = await detectObjects(video);
  const people = detections.filter((d) => d.label === "person");
  if (people.length === 0) {
    return {
      spoken:
        "I do not clearly see a person in the current camera view. Someone outside the frame would not be detected.",
      status: "uncertain",
      detections,
    };
  }
  if (people.length === 1) {
    return {
      spoken: `A person appears to be ${positionPhrase(people[0].position)}.`,
      status: "ok",
      detections: people,
    };
  }
  return {
    spoken: `I can see ${people.length} people nearby in the camera view.`,
    status: "ok",
    detections: people,
  };
}

function handleNavigate(ctx: AgentContext, intent: Intent): AgentResult {
  const query = intent.target || intent.raw;
  const dest = findDestination(query);
  if (!dest) {
    return {
      spoken:
        "I only have a small demo map right now: reception, lift, pharmacy, or exit. Name one of those destinations.",
      status: "uncertain",
    };
  }

  if (ctx.navDestinationId !== dest.id) {
    ctx.setNavState(dest.id, 1);
    return {
      spoken: navigationIntro(dest),
      status: "ok",
    };
  }

  const { spoken, done, nextIndex } = nextNavigationStep(
    dest,
    ctx.navStepIndex,
  );
  ctx.setNavState(done ? null : dest.id, done ? 0 : nextIndex);
  return { spoken, status: "ok" };
}

export async function runAgent(
  utterance: string,
  ctx: AgentContext,
): Promise<AgentResult> {
  const intent = parseIntent(utterance);

  switch (intent.kind) {
    case "help":
      return { spoken: helpMessage(), status: "ok" };
    case "stop":
      ctx.setNavState(null, 0);
      return { spoken: "Stopped. Camera analysis paused for this request.", status: "ok" };
    case "repeat":
      return {
        spoken: ctx.lastSpoken || "I have nothing to repeat yet.",
        status: "ok",
      };
    case "slower":
      return {
        spoken: "I will speak more slowly. Say your next request when ready.",
        status: "ok",
      };
    case "navigate":
      return handleNavigate(ctx, intent);
    case "describe":
    case "read_text":
    case "find_object":
    case "obstacle":
    case "people": {
      const cam = await requireCamera(ctx);
      if (!cam.ok) return cam.result;
      if (intent.kind === "describe") return describeScene(cam.video);
      if (intent.kind === "read_text") return readSign(cam.video);
      if (intent.kind === "find_object") return findObject(cam.video, intent.target);
      if (intent.kind === "obstacle") return checkObstacles(cam.video);
      return checkPeople(cam.video);
    }
    default:
      return {
        spoken: `I am not sure what you need. ${helpMessage()}`,
        status: "uncertain",
      };
  }
}

export type { DetectedObject };
