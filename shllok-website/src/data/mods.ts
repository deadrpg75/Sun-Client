export type Mod = { name: string; icon: string; about: string; old?: boolean; modern?: boolean; shot?: string };
/** old = 1.8.9, modern = 1.21.11 and 26.3. Both by default. */
const m = (name: string, icon: string, about: string, v: "both" | "old" | "modern" = "both", shot?: string): Mod => ({ name, icon, about, old: v !== "modern", modern: v !== "old", shot });
export const GROUPS: { id: string; title: string; about: string; mods: Mod[] }[] = [
  { id: "signature", title: "Signature", about: "The ones that make it Sun Client.", mods: [
    m("Skybeat", "skybeat", "Your song floats in the sky, and the album cover's colours paint it. Seven sky styles.", "old", "skybeat"),
    m("Afterglow", "afterglow", "Record clips, or save the last 30 seconds after something great happens.", "old"),
    m("Sunburn", "sunburn", "Choose the colour players flash when they take damage."),
    m("Focal Point", "focal_point", "Your crosshair changes look when it rests on a target.", "old"),
    m("Halo", "halo", "Hitbox outlines, with a style for each kind of entity.", "old"),
    m("Gravity", "gravity", "Dropped items tumble and lie flat instead of floating.", "old"),
    m("Sundial", "sundial", "Press Sort and your hotbar goes back to the layout you chose.", "old"),
    m("TNT Countdown", "tnt_countdown", "See the time left above lit TNT."),
    m("Shield Status", "shield_status", "Your shield shows red while disabled and green when ready.", "modern"),
    m("Auto GG", "auto_gg", "Says gg in chat when a game ends."),
    m("Chat Tweaks", "chat_tweaks", "Stacks repeated messages and keeps a longer history. 1.8.9 can also copy and screenshot chat."),
  ] },
  { id: "hud", title: "HUD", about: "Only the numbers you want, only where you want them.", mods: [
    m("FPS", "fps", "Frames per second."), m("CPS", "cps", "Clicks per second."),
    m("Keystrokes", "keystrokes", "Your movement keys, mouse buttons and space bar.", "both", "options"),
    m("Armor HUD", "armor_hud", "Your armor by the hotbar, with durability bars."),
    m("Potion Effects", "potion_effects", "Every active effect and its time left."),
    m("Inventory HUD", "inventory_hud", "See your inventory while you play."),
    m("Scoreboard", "scoreboard", "Move it, resize it and hide the score numbers."),
    m("Music", "music", "Spotify or Apple Music, with album art and controls."),
    m("Combo Counter", "combo_counter", "A display of your hits in a row."),
    m("Reach Display", "reach_display", "A readout of how far away your last hit was. It changes nothing in game."),
    m("Direction", "direction", "Which way you're facing."), m("Speed", "speed", "How fast you're moving."),
    m("Memory", "memory", "Memory the game is using."), m("Server Address", "server_address", "The server you're on."),
    m("Day Counter", "day_counter", "Days passed in this world."), m("Pack Display", "pack_display", "Your resource pack's name."),
    m("Ping", "ping", "Your delay to the server."), m("Coordinates", "coordinates", "Where you are in the world."), m("Clock", "clock", "Real-world time."),
    m("Biome", "biome", "The biome you're standing in."), m("Height Limit", "height_limit", "Blocks left before the build limit."),
    m("Item Counter", "item_counter", "How many gapples, pearls and more you carry."), m("Potion Counter", "potion_counter", "How many healing potions are left."),
    m("Cooldowns", "cooldowns", "Time left on pearls, shields and more.", "modern"), m("Totem Tracker", "totem_tracker", "Counts totem pops.", "modern"),
    m("Session Time", "session_time", "How long you've been playing here.", "modern"), m("Sprint Status", "sprint_status", "Shows when you sprint or sneak.", "modern"),
  ] },
  { id: "visual", title: "Visual", about: "A clearer, prettier game.", mods: [
    m("Crosshair", "crosshair", "Pick a style, or draw your own pixel by pixel in the 1.8.9 builder."),
    m("Highlight", "highlight", "Colour and thickness for the block outline."), m("Low Fire", "low_fire", "Lowers the flames on your screen."),
    m("No Hurt Cam", "no_hurt_cam", "Less camera shake when you get hit."), m("Golden Hour", "golden_hour", "Your own time of day, only for you."),
    m("Clear Skies", "clear_skies", "Hides rain, snow and thunder."), m("Solar Font", "solar_font", "A sharp font for menus and the HUD.", "old"),
    m("Telescope", "telescope", "Hold to zoom, scroll to go further."), m("Daylight", "daylight", "Full brightness, even in caves."),
    m("Motion Blur", "motion_blur", "Smooth trails when you turn."), m("Particles", "particles", "More hit particles on your screen."),
    m("Low Shield", "low_shield", "Holds your shield lower on screen.", "modern"), m("Small Totem", "small_totem", "A smaller totem animation.", "modern"),
    m("Hand View", "hand_view", "Size and position of the item you hold.", "modern"), m("Own Name Tag", "own_name_tag", "See your name tag in third person.", "modern"),
  ] },
  { id: "extras", title: "Extras", about: "Small things that save you time.", mods: [
    m("HUD editor", "edit_hud", "Drag, snap and resize, with ready-made presets.", "both", "editor"), m("Solar Mods", "mods", "One panel with every mod, search and an FPS rating for each.", "both", "mods"),
    m("Waypoints", "waypoints", "Mark places and find your way back."), m("Nick Hider", "nick_hider", "Shows a nickname on your screen."),
    m("Toggle Sprint", "toggle_sprint", "Tap once to keep sprinting."), m("Chat Timestamps", "chat_timestamps", "When each message arrived."),
    m("Solar Flare", "solar_flare", "FPS settings, tuned in one press."), m("Cosmetics", "cosmetics", "Your cape and the sun by your name.", "both"),
  ] },
];
export const COUNT = GROUPS.reduce((n, g) => n + g.mods.length, 0);
