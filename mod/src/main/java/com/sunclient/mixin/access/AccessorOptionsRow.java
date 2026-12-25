package com.sunclient.mixin.access;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiOptionsRowList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The two buttons of a row in Minecraft's video option list. */
@Mixin(GuiOptionsRowList.Row.class)
public interface AccessorOptionsRow {
    @Accessor("field_148323_b") GuiButton sun$left();
    @Accessor("field_148324_c") GuiButton sun$right();
}
