import type { ObjectDetection } from "@tensorflow-models/coco-ssd";
import type { DetectedObject } from "./types";
import { positionFromBBox } from "./position";

let modelPromise: Promise<ObjectDetection> | null = null;

async function loadModel(): Promise<ObjectDetection> {
  if (!modelPromise) {
    modelPromise = (async () => {
      await import("@tensorflow/tfjs");
      const cocoSsd = await import("@tensorflow-models/coco-ssd");
      return cocoSsd.load({ base: "lite_mobilenet_v2" });
    })();
  }
  return modelPromise;
}

export async function warmDetectionModel(): Promise<void> {
  await loadModel();
}

export async function detectObjects(
  source: HTMLVideoElement | HTMLCanvasElement | HTMLImageElement,
): Promise<DetectedObject[]> {
  const model = await loadModel();
  const predictions = await model.detect(source, undefined, 0.4);
  const width =
    "videoWidth" in source
      ? source.videoWidth || source.width
      : "naturalWidth" in source
        ? source.naturalWidth || source.width
        : source.width;

  return predictions.map((prediction) => {
    const bbox = prediction.bbox as [number, number, number, number];
    return {
      label: prediction.class,
      score: prediction.score,
      position: positionFromBBox(bbox, width),
      bbox,
    };
  });
}

export function filterByLabel(
  detections: DetectedObject[],
  label: string,
): DetectedObject[] {
  const needle = label.toLowerCase();
  return detections.filter((d) => d.label.toLowerCase().includes(needle));
}

/** Objects that may block a walking path in the lower-center of the frame. */
export function possiblePathObstacles(
  detections: DetectedObject[],
  imageHeight: number,
): DetectedObject[] {
  const blockers = new Set([
    "chair",
    "couch",
    "bench",
    "person",
    "bicycle",
    "car",
    "motorcycle",
    "bus",
    "truck",
    "potted plant",
    "backpack",
    "handbag",
    "suitcase",
    "tv",
    "laptop",
  ]);

  return detections.filter((d) => {
    if (!blockers.has(d.label)) return false;
    const [, y, , h] = d.bbox;
    const bottom = (y + h) / Math.max(imageHeight, 1);
    const inLowerHalf = bottom > 0.45;
    const nearCenter = d.position === "center" || d.position === "left";
    return inLowerHalf && nearCenter;
  });
}
