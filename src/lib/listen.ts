type ListenHandlers = {
  onPartial?: (text: string) => void;
  onFinal?: (text: string) => void;
  onError?: (message: string) => void;
  onEnd?: () => void;
};

type SpeechRecognitionLike = {
  continuous: boolean;
  interimResults: boolean;
  lang: string;
  start: () => void;
  stop: () => void;
  abort: () => void;
  onresult: ((event: SpeechRecognitionEventLike) => void) | null;
  onerror: ((event: { error: string }) => void) | null;
  onend: (() => void) | null;
};

type SpeechRecognitionEventLike = {
  resultIndex: number;
  results: ArrayLike<{
    isFinal: boolean;
    0: { transcript: string };
  }>;
};

declare global {
  interface Window {
    webkitSpeechRecognition?: new () => SpeechRecognitionLike;
    SpeechRecognition?: new () => SpeechRecognitionLike;
  }
}

export function isWebSpeechAvailable(): boolean {
  if (typeof window === "undefined") return false;
  return Boolean(window.SpeechRecognition || window.webkitSpeechRecognition);
}

export class VoiceListener {
  private recognition: SpeechRecognitionLike | null = null;
  private active = false;

  start(handlers: ListenHandlers) {
    if (!isWebSpeechAvailable()) {
      handlers.onError?.(
        "Speech recognition is not available in this browser. Use Chrome or Edge, or set a Wispr Flow key.",
      );
      return;
    }

    const Ctor = window.SpeechRecognition || window.webkitSpeechRecognition;
    if (!Ctor) return;

    this.stop();
    const recognition = new Ctor();
    recognition.continuous = false;
    recognition.interimResults = true;
    recognition.lang = "en-IN";
    this.recognition = recognition;
    this.active = true;

    recognition.onresult = (event) => {
      let interim = "";
      let finalText = "";
      for (let i = event.resultIndex; i < event.results.length; i += 1) {
        const result = event.results[i];
        const transcript = result[0].transcript.trim();
        if (result.isFinal) finalText += `${transcript} `;
        else interim += `${transcript} `;
      }
      if (interim) handlers.onPartial?.(interim.trim());
      if (finalText.trim()) handlers.onFinal?.(finalText.trim());
    };

    recognition.onerror = (event) => {
      if (event.error === "aborted" || event.error === "no-speech") {
        handlers.onEnd?.();
        return;
      }
      handlers.onError?.(event.error);
      handlers.onEnd?.();
    };

    recognition.onend = () => {
      this.active = false;
      handlers.onEnd?.();
    };

    recognition.start();
  }

  stop() {
    if (!this.recognition) return;
    try {
      this.recognition.onresult = null;
      this.recognition.onerror = null;
      this.recognition.onend = null;
      this.recognition.abort();
    } catch {
      // ignore
    }
    this.recognition = null;
    this.active = false;
  }

  get isListening() {
    return this.active;
  }
}
