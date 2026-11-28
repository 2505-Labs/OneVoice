import type { ImagePosition } from "./types";

/** Map a bounding box center-x into left / center / right of the frame. */
export function positionFromBBox(
  bbox: [number, number, number, number],
  imageWidth: number,
): ImagePosition {
  const [x, , width] = bbox;
  const centerX = (x + width / 2) / Math.max(imageWidth, 1);
  if (centerX < 0.33) return "left";
  if (centerX > 0.66) return "right";
  return "center";
}

export function positionPhrase(position: ImagePosition): string {
  switch (position) {
    case "left":
      return "towards your left";
    case "right":
      return "towards your right";
    default:
      return "ahead";
  }
}

export function summarizePositions(
  items: { label: string; position: ImagePosition }[],
  limit = 4,
): string {
  if (items.length === 0) {
    return "I cannot clearly identify recognisable objects in this view.";
  }

  const picked = items.slice(0, limit);
  if (picked.length === 1) {
    const item = picked[0];
    return `There appears to be a ${item.label} ${positionPhrase(item.position)}.`;
  }

  const parts = picked.map(
    (item, index) =>
      `${index === picked.length - 1 ? "and " : ""}a ${item.label} ${positionPhrase(item.position)}`,
  );

  return `There is ${parts.join(", ")}.`;
}
