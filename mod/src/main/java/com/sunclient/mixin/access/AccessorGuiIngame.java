package com.sunclient.mixin.access;

import net.minecraft.client.gui.GuiIngame;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The title / subtitle GuiIngame is showing, and its timer (Titles mod). */
@Mixin(GuiIngame.class)
public interface AccessorGuiIngame {
    @Accessor("displayedTitle") String sun$title();
    @Accessor("displayedTitle") void sun$setTitle(String s);
    @Accessor("displayedSubTitle") String sun$subtitle();
    @Accessor("displayedSubTitle") void sun$setSubtitle(String s);
    @Accessor("titlesTimer") int sun$timer();
    @Accessor("titleFadeIn") int sun$fadeIn();
    @Accessor("titleDisplayTime") int sun$stay();
    @Accessor("titleFadeOut") int sun$fadeOut();
}
