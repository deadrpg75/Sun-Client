export type Cape = { id: string; name: string; a: string; b: string; emblem: number; rarity: string; about: string; starter?: boolean };
export const CAPES: Cape[] = [
  { id: "eclipse", name: "Eclipse", a: "#0a0810", b: "#241018", emblem: 6, rarity: "Legendary", about: "A black sun with a burning gold ring." },
  { id: "afterglow", name: "Afterglow", a: "#3a2a6e", b: "#ff7a5a", emblem: 3, rarity: "Epic", about: "The last light over the horizon." },
  { id: "daybreak", name: "Daybreak", a: "#6f9fe0", b: "#ffd27a", emblem: 1, rarity: "Rare", about: "The first one up." },
  { id: "dawn", name: "Dawn", a: "#FFD27A", b: "#FF7A5A", emblem: 1, rarity: "Starter", about: "A warm sun and its rays.", starter: true },
  { id: "dusk", name: "Dusk", a: "#2A2F6E", b: "#8A3FA6", emblem: 2, rarity: "Starter", about: "A crescent moon after sunset.", starter: true },
  { id: "horizon", name: "Horizon", a: "#6FA8E8", b: "#FFB48A", emblem: 3, rarity: "Starter", about: "Half a sun, right on the line.", starter: true },
  { id: "blossom", name: "Blossom", a: "#FFC0D8", b: "#E86A9A", emblem: 4, rarity: "Starter", about: "Cherry petals stitched in pink.", starter: true },
  { id: "solstice", name: "Solstice", a: "#1A1410", b: "#C8963E", emblem: 5, rarity: "Starter", about: "A gold ring for the longest day.", starter: true },
];
export const INCLUDED: [string, string, string][] = [["Wave", "Emote", "Say hi."], ["Clap", "Emote", "Well played."], ["Bow", "Emote", "GG, with manners."], ["Cheer", "Emote", "Let's go!"], ["Groove", "Emote", "Dance it out."], ["Thinker", "Pose", "Plotting the next game."], ["Campfire log", "Pose", "Sit on an oak log."], ["Sleep in", "Pose", "Asleep under the sky."], ["Water bucket clutch", "Entrance", "Land it in a bucket."], ["UFO drop-in", "Entrance", "Beamed down to the lobby."]];
