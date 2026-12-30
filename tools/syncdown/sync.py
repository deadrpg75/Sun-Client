#!/usr/bin/env python3
"""Copies Sun Client code from the 1.21.11 mod (modern/) down to an older Fabric target, applying API renames.

Usage: sync.py <target> [--check] [file ...]   targets: 1.21.10 (modern1210/, Minecraft 1.21.9-1.21.10)
Paths are relative to src/main/java/com/sunclient; files in the target's KEEP set are hand-ported and never overwritten.
"""
import os, re, sys

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
SRC = os.path.join(ROOT, 'modern/src/main/java/com/sunclient')

# 1.21.11 renamed ResourceLocation to Identifier and split RenderType into RenderTypes
SUBS_1210 = [
    (r'net\.minecraft\.resources\.Identifier\b', 'net.minecraft.resources.ResourceLocation'),
    (r'\bIdentifier\b', 'ResourceLocation'),
    (r'\.identifier\(\)', '.location()'),
    (r'net\.minecraft\.client\.model\.player\.', 'net.minecraft.client.model.'),
    (r'net\.minecraft\.client\.renderer\.rendertype\.RenderTypes\b', 'net.minecraft.client.renderer.RenderType'),
    (r'net\.minecraft\.client\.renderer\.rendertype\.', 'net.minecraft.client.renderer.'),
    (r'\bRenderTypes\.', 'RenderType.'),
    (r'net\.minecraft\.util\.Util\b', 'net.minecraft.Util'),
    (r'\b(cam|camera)\.yRot\(\)', r'\1.getYRot()'), (r'\b(cam|camera)\.xRot\(\)', r'\1.getXRot()'),
    (r'\.forwardVector\(\)', '.getLookVector()'), (r'\.upVector\(\)', '.getUpVector()'), (r'\.leftVector\(\)', '.getLeftVector()'),
    (r'\.getIdentifier\(\)', '.getLocation()'),
    (r'debugEntries\.isOverlayVisible\(\)', 'debugEntries.isF3Visible()'),
    (r'debugEntries\.setOverlayVisible\(', 'debugEntries.setF3Visible('),
    (r'\bm\.init\(at\.width, at\.height\)', 'm.init(net.minecraft.client.Minecraft.getInstance(), at.width, at.height)'),
    (r'parent\.init\(width, height\)', 'parent.init(net.minecraft.client.Minecraft.getInstance(), width, height)'),
    (r'TextureSetup\.singleTexture\(([\w.]+)\.getTextureView\(\), \1\.getSampler\(\)\)', r'TextureSetup.singleTexture(\1.getTextureView())'),
]

# file-specific edits for 1.21.9-1.21.10 (textures carry their own sampling there; no graphics presets yet)
FILE_1210 = {
    'ui/Setups.java': [
        (r'import net\.minecraft\.client\.GraphicsPreset;', 'import net.minecraft.client.GraphicsStatus;'),
        (r'o\.graphicsPreset\(\)\.set\(GraphicsPreset\.CUSTOM\);\n\s*(o\.renderDistance\(\)\.set\(12\))', r'o.graphicsMode().set(GraphicsStatus.FANCY);\n                \1'),
        (r'o\.graphicsPreset\(\)\.set\(GraphicsPreset\.CUSTOM\);', 'o.graphicsMode().set(GraphicsStatus.FAST);'),
        (r'o\.graphicsPreset\(\)\.set\(GraphicsPreset\.FANCY\);', 'o.graphicsMode().set(GraphicsStatus.FANCY);'),
    ],
    'ui/VideoScreen.java': [
        (r'o\.graphicsPreset\(\)', 'o.graphicsMode()'),
        (r'(?m)^.*o\.(maxAnisotropyBit|textureFiltering|cutoutLeaves|improvedTransparency|vignette)\(\).*\n', ''),
    ],
    'hooks/SkyGpu.java': [
        (r'import com\.mojang\.blaze3d\.textures\.GpuSampler;\n', ''),
        (r'\s*private final GpuSampler sampler;', ''),
        (r'sampler = RenderSystem\.getSamplerCache\(\)\.getSampler\((repeatU \? AddressMode\.REPEAT : AddressMode\.CLAMP_TO_EDGE), AddressMode\.CLAMP_TO_EDGE,\s*FilterMode\.LINEAR, FilterMode\.LINEAR, false\);',
         r'texture.setAddressMode(\1, AddressMode.CLAMP_TO_EDGE);\n        texture.setTextureFilter(FilterMode.LINEAR, false);'),
        (r'p\.bindTexture\("Sampler0", view, sampler\);', 'p.bindSampler("Sampler0", view);'),
        (r'\n\s*GpuSampler nearest = [^\n]*', '\n        world.getDepthTexture().setTextureFilter(FilterMode.NEAREST, false);\n        hand.getDepthTexture().setTextureFilter(FilterMode.NEAREST, false);'),
        (r'p\.bindTexture\("(World|Hand)Depth", (\w+)\.getDepthTextureView\(\), nearest\);', r'p.bindSampler("\1Depth", \2.getDepthTextureView());'),
        (r'new Vector3f\(\), new Matrix4f\(\)\)', 'new Vector3f(), new Matrix4f(), 0f)'),
    ],
    'cosmetic/HiGpu.java': [
        (r'sampler = RenderSystem\.getSamplerCache\(\)\.getSampler\(AddressMode\.CLAMP_TO_EDGE, AddressMode\.CLAMP_TO_EDGE,\s*FilterMode\.LINEAR, FilterMode\.LINEAR, levels > 1\);',
         'texture.setAddressMode(AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE);\n        texture.setTextureFilter(FilterMode.LINEAR, levels > 1);'),
    ],
    'hooks/WorldTarget.java': [
        (r'pass\.bindTexture\("InSampler", small\.getColorTextureView\(\), RenderSystem\.getSamplerCache\(\)\.getClampToEdge\(FilterMode\.LINEAR\)\);',
         'small.getColorTexture().setTextureFilter(FilterMode.LINEAR, false);\n            pass.bindSampler("InSampler", small.getColorTextureView());'),
        (r'pass\.bindTexture\("InSampler", from\.getColorTextureView\(\), [^\n]*\n\s*pass\.draw\(0, 3\);',
         'from.getColorTexture().setTextureFilter(FilterMode.LINEAR, false);\n            pass.bindSampler("InSampler", from.getColorTextureView());\n            pass.draw(0, 3);\n            from.getColorTexture().setTextureFilter(FilterMode.NEAREST, false);'),
    ],
    'hooks/HudAlpha.java': [
        (r'(?m)^.*setLineWidth.*\n', ''),
    ],
    'hooks/AfterglowGrab.java': [
        (r'\(long\) w \* h \* 4\)', 'w * h * 4)'),
        (r'copyTextureToBuffer\(small, buf, 0L,', 'copyTextureToBuffer(small, buf, 0,'),
    ],
    'hooks/BackgroundMute.java': [
        (r'mc\.getSoundManager\(\)\.updateCategoryVolume\(SoundSource\.MASTER, gain\);',
         'org.lwjgl.openal.AL10.alListenerf(org.lwjgl.openal.AL10.AL_GAIN, gain * mc.options.getSoundSourceVolume(SoundSource.MASTER));'),
    ],
    # no renderDefaultSprite before 1.21.11: swap the sprite call inside renderWidget instead
    'mixin/gui/AbstractButtonMixin.java': [
        (r'@Inject\(method = "renderDefaultSprite", at = @At\("HEAD"\), cancellable = true\)\n(\s*)private void sun\$button\(GuiGraphics g, CallbackInfo ci\) \{\n(\s*)if \(!MenuTheme\.drawingThemed\(\) \|\| MenuTheme\.packButtons\(\)\) return;',
         '@org.spongepowered.asm.mixin.injection.Redirect(method = "renderWidget", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/ResourceLocation;IIIII)V"))\n'
         '\\1private void sun$button(GuiGraphics g, com.mojang.blaze3d.pipeline.RenderPipeline pipe, net.minecraft.resources.ResourceLocation sprite, int x, int y, int bw, int bh, int col) {\n'
         '\\2if (!MenuTheme.drawingThemed() || MenuTheme.packButtons()) { g.blitSprite(pipe, sprite, x, y, bw, bh, col); return; }'),
        (r'\n\s*ci\.cancel\(\);\n(\s*\}\n\})', r'\n\1'),
    ],
    # renderHitOutline has no line width before 1.21.11
    'mixin/render/LevelRendererMixin.java': [
        (r'BlockOutlineRenderState;IF\)V", ordinal = 1\), index = 6\)', 'BlockOutlineRenderState;I)V", ordinal = 1), index = 6)'),
        (r'\n\s*@ModifyArg\([^\n]*index = 7\)\n\s*private float sun\$width\(float width\) \{\n[^\n]*\n\s*\}\n', '\n'),
    ],
    # 1.21.10 fog / sky methods take a few other parameters
    'mixin/render/FogMixin.java': [
        (r'private void sun\$fog\(Camera camera, int rd, DeltaTracker dt,', 'private void sun$fog(Camera camera, int rd, boolean thick, DeltaTracker dt,'),
    ],
    'mixin/render/SkybeatSkyMixin.java': [
        (r'float partial, Camera camera, SkyRenderState state,', 'float partial, net.minecraft.world.phys.Vec3 camera, SkyRenderState state,'),
        (r'private void sun\$skybeatFog\(Camera camera, float partial, ClientLevel level, int rd, float dark,', 'private void sun$skybeatFog(Camera camera, float partial, ClientLevel level, int rd, float dark, boolean thick,'),
    ],
    'mixin/render/SkybeatDrawMixin.java': [
        (r'float a, float b, float c, net\.minecraft\.world\.level\.MoonPhase phase, float d, float e,', 'float a, int phase, float d, float e,'),
    ],
}

TARGETS = {
    '1.21.10': ('modern1210', SUBS_1210, set(), FILE_1210),
}

def main():
    args = sys.argv[1:]
    if not args or args[0] not in TARGETS:
        sys.exit('target: ' + ', '.join(TARGETS))
    folder, subs, keep, per_file = TARGETS[args.pop(0)]
    dst_root = os.path.join(ROOT, folder, 'src/main/java/com/sunclient')
    keep_path = os.path.join(ROOT, folder, 'KEEP')
    if os.path.exists(keep_path):
        keep = keep | {l.strip() for l in open(keep_path) if l.strip() and not l.startswith('#')}
    check = '--check' in args
    args = [a for a in args if a != '--check']
    rels = args or sorted(os.path.relpath(os.path.join(r, f), SRC)
                          for r, _, fs in os.walk(SRC) for f in fs if f.endswith('.java'))
    changed = []
    for rel in rels:
        if rel in keep and not args:
            continue
        text = open(os.path.join(SRC, rel)).read()
        for a, b in subs:
            text = re.sub(a, b, text)
        for a, b in per_file.get(rel, []):
            new = re.sub(a, b, text)
            if new == text:
                print('warning: edit had no effect in ' + rel + ': ' + a[:60])
            text = new
        dst = os.path.join(dst_root, rel)
        old = open(dst).read() if os.path.exists(dst) else None
        if old == text:
            continue
        changed.append(rel)
        if not check:
            os.makedirs(os.path.dirname(dst), exist_ok=True)
            open(dst, 'w').write(text)
    print(('would change: ' if check else 'updated: ') + (str(len(changed)) + ' files' if changed else 'nothing'))

main()
