export type IntentKind =
  | "describe"
  | "read_text"
  | "find_object"
  | "obstacle"
  | "navigate"
  | "people"
  | "help"
  | "stop"
  | "repeat"
  | "slower"
  | "unknown";

export type Intent = {
  kind: IntentKind;
  raw: string;
  target?: string;
  confidence: number;
};

export type ImagePosition = "left" | "center" | "right";

export type DetectedObject = {
  label: string;
  score: number;
  position: ImagePosition;
  bbox: [number, number, number, number];
};

export type AgentResult = {
  spoken: string;
  status: "ok" | "uncertain" | "needs_camera" | "key_not_set" | "error";
  detections?: DetectedObject[];
  text?: string;
};

export type AppStatus = {
  listening: boolean;
  speaking: boolean;
  cameraOn: boolean;
  processing: boolean;
  lastHeard: string;
  lastSpoken: string;
  voiceSource: "wispr" | "webspeech" | "none";
  modelsReady: boolean;
  keys: {
    wispr: boolean;
    openai: boolean;
  };
};
