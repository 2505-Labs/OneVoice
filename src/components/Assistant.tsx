"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import { runAgent } from "@/lib/agent";
import { warmDetectionModel } from "@/lib/detect";
import { VoiceListener, isWebSpeechAvailable } from "@/lib/listen";
import { warmOcr } from "@/lib/ocr";
import {
  getSpeechRate,
  setSpeechRate,
  slowDownSpeech,
  speak,
  stopSpeaking,
  vibratePattern,
} from "@/lib/speak";
import type { DetectedObject } from "@/lib/types";
import { CameraView, type CameraHandle } from "./CameraView";

type LogItem = {
  id: string;
  role: "user" | "assistant" | "system";
  text: string;
};

const QUICK_PROMPTS = [
  "Describe what's around me",
  "Read this sign",
  "Find my bottle",
  "Is there an obstacle",
  "Take me to reception",
  "Help",
];

export function Assistant() {
  const cameraRef = useRef<CameraHandle>(null);
  const listenerRef = useRef(new VoiceListener());
  const lastSpokenRef = useRef("");
  const navRef = useRef({ destinationId: null as string | null, stepIndex: 0 });

  const [cameraOn, setCameraOn] = useState(false);
  const [listening, setListening] = useState(false);
  const [speaking, setSpeaking] = useState(false);
  const [processing, setProcessing] = useState(false);
  const [modelsReady, setModelsReady] = useState(false);
  const [lastHeard, setLastHeard] = useState("");
  const [lastSpoken, setLastSpoken] = useState("");
  const [partial, setPartial] = useState("");
  const [detections, setDetections] = useState<DetectedObject[]>([]);
  const [logs, setLogs] = useState<LogItem[]>([
    {
      id: "welcome",
      role: "assistant",
      text: "OneVoice is ready. I work alongside screen readers. Turn on the camera, then speak or tap a command.",
    },
  ]);
  const [keys, setKeys] = useState({ wispr: false, openai: false });
  const [voiceSource, setVoiceSource] = useState<"wispr" | "webspeech" | "none">(
    "none",
  );

  const pushLog = useCallback((role: LogItem["role"], text: string) => {
    setLogs((prev) => [
      ...prev.slice(-40),
      { id: `${Date.now()}-${Math.random()}`, role, text },
    ]);
  }, []);

  const announce = useCallback(
    async (text: string, warn = false) => {
      lastSpokenRef.current = text;
      setLastSpoken(text);
      pushLog("assistant", text);
      if (warn) vibratePattern("warn");
      else vibratePattern("done");
      await speak(text, {
        onStart: () => setSpeaking(true),
        onEnd: () => setSpeaking(false),
      });
    },
    [pushLog],
  );

  useEffect(() => {
    fetch("/api/status")
      .then((r) => r.json())
      .then((data) => {
        setKeys({
          wispr: Boolean(data?.keys?.wispr),
          openai: Boolean(data?.keys?.openai),
        });
        if (data?.keys?.wispr) setVoiceSource("wispr");
        else if (isWebSpeechAvailable()) setVoiceSource("webspeech");
        else setVoiceSource("none");
      })
      .catch(() => {
        if (isWebSpeechAvailable()) setVoiceSource("webspeech");
      });

    Promise.allSettled([warmDetectionModel(), warmOcr()]).then(() => {
      setModelsReady(true);
    });

    return () => {
      listenerRef.current.stop();
      stopSpeaking();
      cameraRef.current?.stop();
    };
  }, []);

  const toggleCamera = async () => {
    if (cameraOn) {
      cameraRef.current?.stop();
      setCameraOn(false);
      setDetections([]);
      await announce("Camera assistance stopped.");
      return;
    }
    await cameraRef.current?.start();
    setCameraOn(true);
    vibratePattern("start");
    await announce("Camera assistance started. Point the camera outward.");
  };

  const handleUtterance = useCallback(
    async (utterance: string) => {
      const text = utterance.trim();
      if (!text || processing) return;

      setLastHeard(text);
      setPartial("");
      pushLog("user", text);
      setProcessing(true);
      stopSpeaking();

      try {
        const lower = text.toLowerCase();
        if (/\bslower\b/.test(lower)) {
          slowDownSpeech();
        }

        const result = await runAgent(text, {
          video: cameraRef.current?.video ?? null,
          cameraOn,
          lastSpoken: lastSpokenRef.current,
          navDestinationId: navRef.current.destinationId,
          navStepIndex: navRef.current.stepIndex,
          setNavState: (destinationId, stepIndex) => {
            navRef.current = { destinationId, stepIndex };
          },
        });

        if (result.detections) setDetections(result.detections);
        const warn =
          /obstacle|stop and check|may be a|uncertain/i.test(result.spoken);
        await announce(result.spoken, warn);
      } catch (error) {
        const message =
          error instanceof Error
            ? error.message
            : "Something went wrong while analysing.";
        await announce(
          `I hit a problem: ${message}. Please try again.`,
          true,
        );
      } finally {
        setProcessing(false);
      }
    },
    [announce, cameraOn, processing, pushLog],
  );

  const startListening = () => {
    if (listening || processing || speaking) return;
    stopSpeaking();
    setListening(true);
    vibratePattern("start");
    listenerRef.current.start({
      onPartial: setPartial,
      onFinal: (text) => {
        setListening(false);
        void handleUtterance(text);
      },
      onError: (message) => {
        setListening(false);
        pushLog("system", `Listen error: ${message}`);
      },
      onEnd: () => setListening(false),
    });
  };

  const stopAll = () => {
    listenerRef.current.stop();
    stopSpeaking();
    setListening(false);
    setSpeaking(false);
    setProcessing(false);
    navRef.current = { destinationId: null, stepIndex: 0 };
    pushLog("system", "Stopped.");
  };

  return (
    <div className="app-shell">
      <header className="hero">
        <p className="eyebrow">Wispr Flow hackathon · Everyday access</p>
        <h1>OneVoice</h1>
        <p className="tagline">
          Voice-first vision and cautious navigation for blind users. Works
          without API keys.
        </p>
      </header>

      <section className="status-strip" aria-live="polite">
        <StatusChip
          label={cameraOn ? "Camera on" : "Camera off"}
          tone={cameraOn ? "good" : "muted"}
        />
        <StatusChip
          label={
            listening
              ? "Listening"
              : processing
                ? "Analysing"
                : speaking
                  ? "Speaking"
                  : "Idle"
          }
          tone={listening || processing ? "accent" : "muted"}
        />
        <StatusChip
          label={modelsReady ? "Models ready" : "Loading models"}
          tone={modelsReady ? "good" : "warn"}
        />
        <StatusChip
          label={
            keys.wispr
              ? "Wispr key set"
              : "Wispr key not set"
          }
          tone={keys.wispr ? "good" : "warn"}
        />
      </section>

      <div className="main-grid">
        <CameraView
          ref={cameraRef}
          active={cameraOn}
          detections={detections}
          onError={(message) => {
            pushLog("system", message);
            void announce(message, true);
          }}
        />

        <section className="panel" aria-label="Conversation">
          <div className="live-line" aria-live="assertive" aria-atomic="true">
            {partial
              ? `Hearing: ${partial}`
              : lastSpoken
                ? lastSpoken
                : "Waiting for a request."}
          </div>

          <div className="log" role="log" aria-relevant="additions">
            {logs.map((item) => (
              <p key={item.id} className={`log-item log-item--${item.role}`}>
                <span className="log-role">
                  {item.role === "user"
                    ? "You"
                    : item.role === "assistant"
                      ? "OneVoice"
                      : "System"}
                </span>
                {item.text}
              </p>
            ))}
          </div>

          {lastHeard && (
            <p className="muted tiny">Last heard: {lastHeard}</p>
          )}
        </section>
      </div>

      <section className="controls" aria-label="Controls">
        <button
          type="button"
          className={`btn btn-primary ${listening ? "btn-pulse" : ""}`}
          onClick={startListening}
          disabled={processing}
        >
          {listening ? "Listening…" : "Hold-free listen"}
        </button>
        <button
          type="button"
          className="btn"
          onClick={() => void toggleCamera()}
        >
          {cameraOn ? "Stop camera" : "Start camera"}
        </button>
        <button type="button" className="btn btn-danger" onClick={stopAll}>
          Stop
        </button>
        <button
          type="button"
          className="btn"
          onClick={() => {
            setSpeechRate(getSpeechRate() - 0.1);
            void announce("Speaking slower.");
          }}
        >
          Slower
        </button>
      </section>

      <section className="quick" aria-label="Quick commands">
        {QUICK_PROMPTS.map((prompt) => (
          <button
            key={prompt}
            type="button"
            className="chip-btn"
            disabled={processing}
            onClick={() => void handleUtterance(prompt)}
          >
            {prompt}
          </button>
        ))}
      </section>

      <footer className="footer">
        <p>
          Voice input: {voiceSource === "wispr" ? "Wispr Flow" : voiceSource === "webspeech" ? "Browser speech" : "Unavailable"}.
          {" "}
          Scene AI: {keys.openai ? "OpenAI available" : "on-device detection (OpenAI key not set)"}.
        </p>
        <p className="muted tiny">
          Assistive aid only — not a replacement for a cane, guide dog, or
          orientation training. Never claims a path is clear.
        </p>
      </footer>
    </div>
  );
}

function StatusChip({
  label,
  tone,
}: {
  label: string;
  tone: "good" | "warn" | "accent" | "muted";
}) {
  return <span className={`chip chip--${tone}`}>{label}</span>;
}
