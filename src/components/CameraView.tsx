"use client";

import { forwardRef, useEffect, useImperativeHandle, useRef } from "react";

export type CameraHandle = {
  video: HTMLVideoElement | null;
  start: () => Promise<void>;
  stop: () => void;
};

type Props = {
  active: boolean;
  onError: (message: string) => void;
  detections?: { bbox: [number, number, number, number]; label: string }[];
};

export const CameraView = forwardRef<CameraHandle, Props>(function CameraView(
  { active, onError, detections = [] },
  ref,
) {
  const videoRef = useRef<HTMLVideoElement>(null);
  const canvasRef = useRef<HTMLCanvasElement>(null);
  const streamRef = useRef<MediaStream | null>(null);

  useImperativeHandle(ref, () => ({
    get video() {
      return videoRef.current;
    },
    async start() {
      if (streamRef.current) return;
      try {
        const stream = await navigator.mediaDevices.getUserMedia({
          video: {
            facingMode: { ideal: "environment" },
            width: { ideal: 1280 },
            height: { ideal: 720 },
          },
          audio: false,
        });
        streamRef.current = stream;
        if (videoRef.current) {
          videoRef.current.srcObject = stream;
          await videoRef.current.play();
        }
      } catch {
        onError(
          "Camera permission was denied or unavailable. OneVoice needs camera access for vision features.",
        );
      }
    },
    stop() {
      streamRef.current?.getTracks().forEach((track) => track.stop());
      streamRef.current = null;
      if (videoRef.current) videoRef.current.srcObject = null;
    },
  }));

  useEffect(() => {
    return () => {
      streamRef.current?.getTracks().forEach((track) => track.stop());
    };
  }, []);

  useEffect(() => {
    const video = videoRef.current;
    const canvas = canvasRef.current;
    if (!video || !canvas) return;
    const ctx = canvas.getContext("2d");
    if (!ctx) return;

    let frame = 0;
    const draw = () => {
      if (video.videoWidth) {
        canvas.width = video.videoWidth;
        canvas.height = video.videoHeight;
        ctx.clearRect(0, 0, canvas.width, canvas.height);
        for (const det of detections) {
          const [x, y, w, h] = det.bbox;
          ctx.strokeStyle = "#F5C542";
          ctx.lineWidth = 3;
          ctx.strokeRect(x, y, w, h);
          ctx.fillStyle = "rgba(20, 24, 28, 0.75)";
          ctx.fillRect(x, Math.max(0, y - 28), Math.min(220, w), 28);
          ctx.fillStyle = "#F5C542";
          ctx.font = "18px Atkinson Hyperlegible, sans-serif";
          ctx.fillText(det.label, x + 8, Math.max(18, y - 8));
        }
      }
      frame = requestAnimationFrame(draw);
    };
    frame = requestAnimationFrame(draw);
    return () => cancelAnimationFrame(frame);
  }, [detections]);

  return (
    <div
      className={`camera-shell ${active ? "camera-shell--on" : "camera-shell--off"}`}
      aria-label={active ? "Camera preview active" : "Camera preview off"}
    >
      <video
        ref={videoRef}
        className="camera-video"
        playsInline
        muted
        aria-hidden={!active}
      />
      <canvas ref={canvasRef} className="camera-overlay" aria-hidden="true" />
      {!active && (
        <div className="camera-placeholder">
          <p>Camera off</p>
          <p className="muted">Turn on camera assistance when you want vision help.</p>
        </div>
      )}
    </div>
  );
});
