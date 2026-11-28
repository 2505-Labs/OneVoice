import type { Worker } from "tesseract.js";

let workerPromise: Promise<Worker> | null = null;

async function getWorker(): Promise<Worker> {
  if (!workerPromise) {
    workerPromise = (async () => {
      const { createWorker } = await import("tesseract.js");
      const worker = await createWorker("eng");
      return worker;
    })();
  }
  return workerPromise;
}

export async function warmOcr(): Promise<void> {
  await getWorker();
}

export async function readTextFromCanvas(
  canvas: HTMLCanvasElement,
): Promise<{ text: string; confidence: number }> {
  const worker = await getWorker();
  const result = await worker.recognize(canvas);
  const text = (result.data.text || "").replace(/\s+/g, " ").trim();
  const confidence = result.data.confidence ?? 0;
  return { text, confidence };
}

export function captureFrame(
  video: HTMLVideoElement,
): HTMLCanvasElement | null {
  if (!video.videoWidth || !video.videoHeight) return null;
  const canvas = document.createElement("canvas");
  canvas.width = video.videoWidth;
  canvas.height = video.videoHeight;
  const ctx = canvas.getContext("2d");
  if (!ctx) return null;
  ctx.drawImage(video, 0, 0, canvas.width, canvas.height);
  return canvas;
}
