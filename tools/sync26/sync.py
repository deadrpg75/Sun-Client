#!/usr/bin/env python3
"""Copies Sun Client code from the 1.21.11 mod (modern/) to the 26.4 mod (modern26/), applying the 26.x API renames.

Usage: sync.py [--check] [file ...]   (paths relative to src/main/java/com/sunclient; default: every file not in KEEP)
--check only reports which files would differ after renaming (to spot hand-ported 26.x files).
"""
import os, re, sys

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
SRC = os.path.join(ROOT, 'modern/src/main/java/com/sunclient')
DST = os.path.join(ROOT, 'modern26/src/main/java/com/sunclient')

# files that were ported by hand for 26.x (mixins on changed classes, SDL input, window): never overwritten
KEEP = {
    'mixin/render/EmoteCameraMixin.java',
    'mixin/HolderReferenceAccess.java',
    'ui/WebImage.java', 'mixin/gui/TextBoxMixin.java', 'util/BrowseTest.java',
    "hooks/AfterglowGrab.java",
    # OpenGL buffer uploads of 1.21.x; 26.4 draws with Vulkan
    "hooks/FreshBuffer.java", "mixin/render/GlBufferAccess.java", "mixin/render/FreshBufferMixin.java", "mixin/render/MinimapBufferMixin.java",
    "hooks/FreeFrames.java", "mixin/FreeFramesMixin.java",
    "hooks/FramePasses.java", "mixin/render/TextureViewMixin.java", "mixin/render/FramePassesMixin.java", "mixin/render/OutlinePassMixin.java",
    "hooks/AfterglowToast.java",
    "mixin/AfterglowMixin.java",
    "mixin/render/WavyCapeMixin.java",
    "mixin/render/FogMixin.java",
    "mixin/render/RewindHideMixin.java",
    "mixin/render/SkybeatSkyMixin.java",
    "mixin/render/SkybeatDrawMixin.java",
    "hooks/SkyGpu.java",
    "mixin/render/SkybeatLyricsMixin.java",
    "rewind/RewindSwing.java",
    "mixin/ScrollTooltipsMixin.java",
    "mixin/render/ItemPhysicsMixin.java",
    "mixin/MomentumMixin.java",
    "mixin/TabPingMixin.java",
    "hooks/GlintTint.java",
    "mixin/ViewBobbingMixin.java",
    "mixin/TitlesMixin.java",
    'mixin/gui/PipDepthMixin.java', 'ui/Keyboard.java', 'ui/Mouse.java', 'hooks/RetinaSwitch.java', 'hooks/MacFullscreen.java', 'mixin/WindowMixin.java', 'mixin/MinecraftMixin.java',
    'mixin/ChatComponentMixin.java', 'mixin/ClientLevelDataMixin.java', 'mixin/MouseHandlerMixin.java',
    'mixin/render/ItemInHandRendererMixin.java', 'mixin/render/LightTextureMixin.java', 'mixin/render/LevelRendererMixin.java',
    'mixin/render/ScreenEffectRendererMixin.java', 'mixin/render/GameRendererMixin.java', 'mixin/render/LivingEntityRendererMixin.java',
    'mixin/gui/AbstractButtonMixin.java', 'mixin/gui/AbstractSliderButtonMixin.java', 'mixin/gui/ScreenThemeMixin.java',
    'mixin/gui/EditBoxMixin.java', 'mixin/gui/SelectionListMixin.java', 'mixin/gui/ScrollbarMixin.java', 'mixin/gui/TooltipMixin.java',
    'util/AutoTest.java', 'SunClient.java', 'mixin/gui/TabButtonMixin.java', 'module/mods/MotionBlur.java',
    'hooks/HudAlpha.java', 'module/hud/ScoreboardHud.java', 'mixin/gui/GuiRenderStateMixin.java', 'mixin/gui/GuiRendererMixin.java',
    'module/mods/SkinLayers3D.java', 'mixin/render/PlayerModelMixin.java', 'mixin/render/PlayerModelAccess.java',
    'mixin/render/AvatarRendererMixin.java', 'mixin/render/ModelPartMixin.java',
    'hooks/OverlayTextureHook.java', 'mixin/render/OverlayTextureMixin.java', 'cosmetic/HiTex.java', 'hud/HudRenderer.java',
    'mixin/render/SkinTextureDownloaderMixin.java', 'hooks/SkinPixels.java', 'compat/Tex26.java', 'hooks/WorldTarget.java', 'mixin/render/WorldScaleMixin.java', 'mixin/SurfaceMixin.java', 'mixin/MainTargetAccess.java',
    'ui/Preview.java', 'mixin/render/GuiSkinRendererMixin.java', 'cosmetic/HiGpu.java', 'mixin/render/GameRendererFrameMixin.java', 'hooks/PartyCommand.java',
}

SUBS = [
    (r'\bmc\.player\.swinging\b', 'mc.player.getSwingAnimation(1f) > 0'),
    (r'\bb\.visible\b', 'b.isVisible()'),
    (r"tex\.getTextureView\(\), tex\.getSampler\(\)", "tex.textureView(), tex.sampler()"),
    (r"handleInventoryMouseClick\(", "handleContainerInput("),
    (r"net\.minecraft\.world\.inventory\.ClickType\.", "net.minecraft.world.inventory.ContainerInput."),
    (r'import net\.minecraft\.client\.gui\.GuiGraphics;', 'import net.minecraft.client.gui.GuiGraphicsExtractor;'),
    (r'\bnet\.minecraft\.client\.gui\.GuiGraphics\b(?!Extractor)', 'net.minecraft.client.gui.GuiGraphicsExtractor'),
    (r'\bGuiGraphics\b(?!Extractor)', 'GuiGraphicsExtractor'),
    (r'net\.minecraft\.client\.gui\.render\.state\.', 'net.minecraft.client.renderer.state.gui.'),
    # 26.4: GUI drawing takes a GuiPipeline; world pipelines moved to client.renderer.pipeline
    (r'RenderPipelines\.GUI_TEXTURED\b', 'net.minecraft.client.gui.GuiPipeline.TEXTURED'),
    (r'RenderPipelines\.GUI\b', 'net.minecraft.client.gui.GuiPipeline.DEFAULT'),
    (r'public RenderPipeline pipeline\(\)', 'public net.minecraft.client.gui.GuiPipeline pipeline()'),
    (r'net\.minecraft\.client\.renderer\.RenderPipelines\b', 'net.minecraft.client.renderer.pipeline.RenderPipelines'),
    (r'\.isHoveredOrFocused\(\)', '.isHighlighted()'),
    (r'SimpleSoundInstance\.forUI\((\w+), ', r'SimpleSoundInstance.forUI(net.minecraft.core.Holder.direct(\1), '),
    (r'Minecraft\.getInstance\(\)\.getTextureManager\(\)\.register\(([\w.]+), new DynamicTexture\(\(\) -> ("[^"]*"), (\w+)\)\);',
     r'com.sunclient.compat.Tex26.register(\1, \2, \3);\n        \3.close();'),
    (r'import net\.minecraft\.client\.renderer\.texture\.DynamicTexture;\n', ''),
    (r'Optional\.empty\(\); \},\n(\s*)net\.minecraft\.network\.chat\.Style\.EMPTY\);',
     r'Optional.<net.minecraft.util.Unit>empty(); },\n\1net.minecraft.util.Unit.INSTANCE, net.minecraft.network.chat.Style.EMPTY);'),
    (r'\.drawString\(', '.text('), (r'\.drawCenteredString\(', '.centeredText('),
    (r'\.renderItem\(', '.item('), (r'\.renderFakeItem\(', '.fakeItem('), (r'\.renderItemDecorations\(', '.itemDecorations('),
    (r'"getCloudsType"', '"getCloudStatus"'),
    (r'\.submitSkinRenderState\(', '.skin('), (r'\.submitGuiElement\(', '.addGuiElement('),
    (r'\bmc\.screen\b', 'mc.gui.screen()'), (r'\bminecraft\.screen\b', 'minecraft.gui.screen()'),
    (r'Minecraft\.getInstance\(\)\.screen\b', 'Minecraft.getInstance().gui.screen()'),
    (r'\bmc\.setScreen\(', 'mc.gui.setScreen('), (r'\bminecraft\.setScreen\(', 'minecraft.gui.setScreen('),
    (r'Minecraft\.getInstance\(\)\.setScreen\(', 'Minecraft.getInstance().gui.setScreen('),
    (r'(\bmc|Minecraft\.getInstance\(\)|minecraft)\.options\.hideGui', r'\1.gui.hud.isHidden()'),
    (r'\.gui\.getChat\(\)', '.gui.hud.getChat()'),
    (r'\bGui\.getMobEffectSprite\(', 'net.minecraft.client.gui.Hud.getMobEffectSprite('),
    (r'\.getDayTime\(\)', '.getOverworldClockTime()'),
    (r'net\.fabricmc\.fabric\.api\.client\.keybinding\.v1\.KeyBindingHelper', 'net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper'),
    (r'KeyBindingHelper\.registerKeyBinding\(', 'KeyMappingHelper.registerKeyMapping('),
    (r'levelRenderer\.allChanged\(\)', 'levelExtractor.allChanged()'),
    (r'net\.minecraft\.util\.Util\.getPlatform\(\)\.openFile\((\w+)\);', r'com.mojang.blaze3d.Blaze3D.openPath(\1.toPath());'),
    (r'public void render\(GuiGraphicsExtractor (\w+), int (\w+), int (\w+), float (\w+)\)\s*\{',
     r'public void extractRenderState(GuiGraphicsExtractor \1) {\n        int \2 = \1.mouseX(), \3 = \1.mouseY(); float \4 = \1.deltaTracker().getGameTimeDeltaPartialTick(true);'),
    (r'public void renderBackground\(GuiGraphicsExtractor (\w+), int (\w+), int (\w+), float (\w+)\)\s*\{',
     r'public void extractBackground(GuiGraphicsExtractor \1) {\n        int \2 = \1.mouseX(), \3 = \1.mouseY(); float \4 = \1.deltaTracker().getGameTimeDeltaPartialTick(true);'),
    (r'super\.render\((\w+), \w+, \w+, \w+\);', r'super.extractRenderState(\1);'),
    (r'super\.renderBackground\((\w+), \w+, \w+, \w+\);', r'super.extractBackground(\1);'),
    (r'import net\.minecraft\.client\.model\.player\.PlayerModel;', 'import net.minecraft.client.model.Model;'),
    (r'\bPlayerModel (wide|slim|model)\b', r'Model.Simple \1'),
    (r'private PlayerModel wide, slim;', 'private Model.Simple wide, slim;'),
    (r'private PlayerModel meWide, meSlim;', 'private Model.Simple meWide, meSlim;'),
    (r'new PlayerModel\((mc\.getEntityModels\(\)\.bakeLayer\(ModelLayers\.\w+\)), (true|false)\)',
     r'new Model.Simple(\1, net.minecraft.client.renderer.rendertype.RenderTypes::entityTranslucent)'),
    (r'\.displayClientMessage\(([^;]*?), false\);', r'.sendSystemMessage(\1);'),
    (r'\.displayClientMessage\(([^;]*?), true\);', r'.sendOverlayMessage(\1);'),
    (r'\.getMainCamera\(\)', '.mainCamera()'),
    (r'\bmc\.getMainRenderTarget\(\)', 'mc.gameRenderer.mainRenderTarget()'),
    (r'getChat\(\)\.addMessage\(', 'getChat().addClientSystemMessage('),
    (r'parent\.render\(g, -1, -1, pt\)', 'parent.extractRenderState(g)'),
    # mouse buttons: 26.x reports SDL numbers
    (r'\bint button = e\.button\(\);', 'int button = Mouse.button(e.button());'),
    (r'\be\.button\(\) == 0\b', 'Mouse.button(e.button()) == 0'),
    (r'\(int\) e\.y\(\), e\.button\(\)\)', '(int) e.y(), Mouse.button(e.button()))'),
]

def port(text, awt=False):
    for a, b in SUBS:
        if awt and ('drawString' in a or 'PlayerModel' in a or 'MultiBufferSource' in a):
            continue          # AWT painting keeps drawString; cosmetics use PlayerModel / collectors directly
        text = re.sub(a, b, text)
    return text

def files(args):
    if args:
        return args
    out = []
    for root, _, fs in os.walk(SRC):
        for f in fs:
            if f.endswith('.java'):
                rel = os.path.relpath(os.path.join(root, f), SRC)
                if rel not in KEEP:
                    out.append(rel)
    return sorted(out)

def main():
    check = '--check' in sys.argv
    args = [a for a in sys.argv[1:] if a != '--check']
    changed = []
    for rel in files(args):
        text = open(os.path.join(SRC, rel)).read()
        # cosmetics paint with AWT, whose drawString must stay
        new = port(text, rel.startswith('cosmetic/'))
        dst = os.path.join(DST, rel)
        old = open(dst).read() if os.path.exists(dst) else None
        if old == new:
            continue
        changed.append(rel)
        if not check:
            os.makedirs(os.path.dirname(dst), exist_ok=True)
            open(dst, 'w').write(new)
    print(('would change: ' if check else 'updated: ') + (', '.join(changed) if changed else 'nothing'))

main()
