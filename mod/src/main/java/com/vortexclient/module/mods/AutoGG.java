package com.vortexclient.module.mods;

import com.vortexclient.module.Category;
import com.vortexclient.module.Module;
import com.vortexclient.module.setting.BoolSetting;
import com.vortexclient.module.setting.ModeSetting;
import com.vortexclient.module.setting.NumberSetting;
import net.minecraft.util.EnumChatFormatting;

import java.util.regex.Pattern;

/**
 * Says "gg" when a game ends. The end of a game is recognised from the summary servers print in chat
 * (Hypixel Bed Wars, Duels / The Bridge, SkyWars, Murder Mystery, arcade games... and the usual "Winner:"
 * lines of other servers). Once per game, after a short delay.
 */
public class AutoGG extends Module {
    public static AutoGG INSTANCE;

    private final ModeSetting message = add(new ModeSetting("Message", "gg", "GG", "gg wp", "Good game", "gg!"));
    private final NumberSetting delay = add(new NumberSetting("Delay", 1, 0, 5, 0.5, " s"));
    private final BoolSetting secondMessage = add(new BoolSetting("Also say \"wp\"", false));
    private final BoolSetting allChat = add(new BoolSetting("Hypixel: send to all chat", true));

    /** End-of-game lines, matched against the message without colours, trimmed. */
    private static final Pattern[] TRIGGERS = {
            Pattern.compile("^1st Killer - .+"),                                   // Bed Wars, SkyWars
            Pattern.compile("^1st Place ?[-:] .+"),                                 // arcade, Build Battle, TNT games
            Pattern.compile("^1st - .+"),
            Pattern.compile("^Winn(er|ers|ing Team)( #1 \\(.*\\))? ?[-:] ?.+"),     // Duels, The Bridge, Mega Walls, most servers
            Pattern.compile("^Winner(s)?: .+"),
            Pattern.compile(".+ WINNER!.*"),                                       // Duels summary
            Pattern.compile("^WINNER! .+"),
            Pattern.compile("^.+ won the (game|match|duel|round)!?$"),
            Pattern.compile("^Most Wool Placed - .+"),                             // Wool Wars / Capture the Wool
            Pattern.compile("^Top Survivors?$"),
            Pattern.compile("^Top Seeker: .+"),                                    // Hide and Seek
            Pattern.compile("^Murderer: .+ \\(\\d+ Kills?\\)$"),                   // Murder Mystery
            Pattern.compile("^(Match|Game) (Results|Summary|Over)!?$"),
            Pattern.compile("^Your Overall Winstreak: .+"),
            Pattern.compile("^You (won|lost) the (game|match|duel)!?.*"),
            Pattern.compile("^(VICTORY|DEFEAT|GAME OVER)!?$"),
    };

    private long lastSent;
    private int sendIn = -1;

    public AutoGG() {
        super("Auto GG", "Says gg in chat when a game ends", Category.MODS, false);
        INSTANCE = this;
    }

    /** True for a server's end-of-game line ("Winner: …", "1st Killer - …"), colours already removed. Used by Sun Coach too. */
    public static boolean isGameEnd(String line) {
        line = line.trim();
        if (line.isEmpty() || line.length() > 120) return false;
        if (line.matches("^(\\[[^]]+] ?)?\\w{1,16}: .*") && !line.startsWith("Winner") && !line.startsWith("Top Seeker") && !line.startsWith("Murderer")) return false;
        for (Pattern p : TRIGGERS) if (p.matcher(line).matches()) return true;
        return false;
    }

    /** Called with every chat message (not the action bar). */
    public void onChat(String formatted) {
        if (!isEnabled() || mc.thePlayer == null || sendIn >= 0) return;
        String line = EnumChatFormatting.getTextWithoutFormattingCodes(formatted).trim();
        if (line.isEmpty() || line.length() > 120) return;
        // a player typing "Winner: me" in chat shouldn't count: chat messages contain "name: text" with a rank or colon early on
        if (line.matches("^(\\[[^]]+] ?)?\\w{1,16}: .*") && !line.startsWith("Winner") && !line.startsWith("Top Seeker") && !line.startsWith("Murderer")) return;
        for (Pattern p : TRIGGERS) {
            if (p.matcher(line).matches()) {
                // one gg per game: summaries print several matching lines
                if (System.currentTimeMillis() - lastSent < 10_000) return;
                lastSent = System.currentTimeMillis();
                sendIn = (int) Math.round(delay.get() * 20);
                return;
            }
        }
    }

    private int wpIn = -1;

    @Override
    public void onTick() {
        if (wpIn >= 0 && wpIn-- == 0) send("wp");
        if (sendIn >= 0 && sendIn-- == 0) {
            send(message.get());
            if (secondMessage.on()) wpIn = 20;      // a second later, so the server's spam filter lets it through
        }
    }

    private void send(String text) {
        if (mc.thePlayer != null) mc.thePlayer.sendChatMessage((hypixel() && allChat.on() ? "/ac " : "") + text);
    }

    @Override
    protected void onDisable() { sendIn = wpIn = -1; }

    private boolean hypixel() {
        return mc.getCurrentServerData() != null && mc.getCurrentServerData().serverIP != null
                && mc.getCurrentServerData().serverIP.toLowerCase().contains("hypixel");
    }
}
