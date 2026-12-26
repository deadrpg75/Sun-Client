package com.sunclient.mixin.mods;

import com.sunclient.util.QuadIndex;
import net.minecraft.client.renderer.vertex.VertexBuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Solar Flare → chunk and sky buffers drawn as indexed triangles (see QuadIndex). */
@Mixin(VertexBuffer.class)
public abstract class MixinQuadIndex {
    @Redirect(method = "drawArrays", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL11;glDrawArrays(III)V", remap = false), require = 0)
    private void sun$triangles(int mode, int first, int count) {
        if (!QuadIndex.draw(mode, first, count)) org.lwjgl.opengl.GL11.glDrawArrays(mode, first, count);
    }
}
