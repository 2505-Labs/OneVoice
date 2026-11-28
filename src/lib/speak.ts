type SpeakOptions = {
  rate?: number;
  onStart?: () => void;
  onEnd?: () => void;
};

let currentUtterance: SpeechSynthesisUtterance | null = null;
let speechRate = 1;

export function setSpeechRate(rate: number) {
  speechRate = Math.min(1.4, Math.max(0.6, rate));
}

export function getSpeechRate() {
  return speechRate;
}

export function slowDownSpeech() {
  setSpeechRate(speechRate - 0.15);
}

export function stopSpeaking() {
  if (typeof window === "undefined") return;
  window.speechSynthesis.cancel();
  currentUtterance = null;
}

export function speak(text: string, options: SpeakOptions = {}): Promise<void> {
  return new Promise((resolve) => {
    if (typeof window === "undefined" || !window.speechSynthesis) {
      options.onEnd?.();
      resolve();
      return;
    }

    stopSpeaking();
    const utterance = new SpeechSynthesisUtterance(text);
    utterance.rate = options.rate ?? speechRate;
    utterance.lang = "en-IN";
    currentUtterance = utterance;

    utterance.onstart = () => options.onStart?.();
    utterance.onend = () => {
      currentUtterance = null;
      options.onEnd?.();
      resolve();
    };
    utterance.onerror = () => {
      currentUtterance = null;
      options.onEnd?.();
      resolve();
    };

    window.speechSynthesis.speak(utterance);
  });
}

export function vibratePattern(kind: "warn" | "done" | "start" = "done") {
  if (typeof navigator === "undefined" || !navigator.vibrate) return;
  const patterns: Record<typeof kind, number | number[]> = {
    start: 40,
    done: [30, 40, 30],
    warn: [80, 60, 80, 60, 120],
  };
  navigator.vibrate(patterns[kind]);
}
