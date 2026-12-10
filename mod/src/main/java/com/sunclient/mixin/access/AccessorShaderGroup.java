package com.sunclient.mixin.access;

import net.minecraft.client.shader.Shader;
import net.minecraft.client.shader.ShaderGroup;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

/** The passes of a post shader (Menu Blur sets their Radius uniform). */
@Mixin(ShaderGroup.class)
public interface AccessorShaderGroup {
    @Accessor("listShaders") List<Shader> sun$shaders();
}
