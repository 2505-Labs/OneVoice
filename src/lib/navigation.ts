export type MappedDestination = {
  id: string;
  name: string;
  aliases: string[];
  steps: string[];
};

/** Small demo map for hackathon — hospital lobby style route. */
export const DEMO_DESTINATIONS: MappedDestination[] = [
  {
    id: "reception",
    name: "reception",
    aliases: ["reception", "front desk", "lobby desk", "help desk"],
    steps: [
      "The mapped route shows reception ahead. Keep the corridor wall on your right if you can feel it.",
      "There may be a waiting area on your left. Continue carefully straight.",
      "Reception should be near the end of this mapped segment. Please pause and confirm with staff or a landmark before assuming you have arrived.",
    ],
  },
  {
    id: "lift",
    name: "lift",
    aliases: ["lift", "elevator", "lifts"],
    steps: [
      "The map indicates the lift area ahead and slightly to the left.",
      "Approach slowly. Lift doors and thresholds can be hard to judge by camera alone.",
      "I cannot verify the floor or which lift is open. Please use tactile cues and ask for help if needed.",
    ],
  },
  {
    id: "pharmacy",
    name: "pharmacy",
    aliases: ["pharmacy", "chemist", "medical store"],
    steps: [
      "The mapped route suggests following the main corridor, then turning left near the pharmacy signs.",
      "Listen for OCR of pharmacy or medicine signs if you want confirmation.",
      "I can only confirm arrival with a mapped landmark or clearer location data. Please verify before collecting medicines.",
    ],
  },
  {
    id: "exit",
    name: "exit",
    aliases: ["exit", "way out", "entrance", "main door"],
    steps: [
      "The map shows an exit route towards the main entrance behind you relative to reception.",
      "Move carefully and check for doors or glass. Camera detection can miss transparent doors.",
      "Pause before outdoor traffic. I will not instruct you to cross a road from camera analysis alone.",
    ],
  },
];

export function findDestination(query: string): MappedDestination | null {
  const q = query.toLowerCase().trim();
  for (const dest of DEMO_DESTINATIONS) {
    if (dest.aliases.some((alias) => q.includes(alias) || alias.includes(q))) {
      return dest;
    }
  }
  return null;
}

export function navigationIntro(dest: MappedDestination): string {
  return (
    `I have a demo indoor map for ${dest.name}. ` +
    `${dest.steps[0]} ` +
    "This is cautious guidance from a mapped test route, not a guarantee that the path is clear."
  );
}

export function nextNavigationStep(
  dest: MappedDestination,
  stepIndex: number,
): { spoken: string; done: boolean; nextIndex: number } {
  if (stepIndex >= dest.steps.length) {
    return {
      spoken: `I cannot verify that you have arrived at ${dest.name} without a reliable location reference. Please confirm with a landmark or staff.`,
      done: true,
      nextIndex: stepIndex,
    };
  }
  const spoken = dest.steps[stepIndex];
  const nextIndex = stepIndex + 1;
  return {
    spoken,
    done: nextIndex >= dest.steps.length,
    nextIndex,
  };
}
