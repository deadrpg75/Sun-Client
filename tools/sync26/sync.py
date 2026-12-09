#!/usr/bin/env python3
"""Copies Sun Client code from the 1.21.11 mod (modern/) to the 26.3 mod (modern26/), applying the 26.x API renames.

Usage: sync.py [--check] [file ...]   (paths relative to src/main/java/com/sunclient; default: every file not in KEEP)
--check only reports which files would differ after renaming (to spot hand-ported 26.3 files).
"""
import os, re, sys

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
SRC = os.path.join(ROOT, 'modern/src/main/java/com/sunclient')
DST = os.path.join(ROOT, 'modern26/src/main/java/com/sunclient')

# files that were ported by hand for 26.x (mixins on changed classes, SDL input, window): never overwritten
KEEP = {
    'ui/Keyboard.java', 'ui/Mouse.java', 'hooks/RetinaSwitch.java', 'mixin/WindowMixin.java', 'mixin/MinecraftMixin.java',
    'mixin/ChatComponentMixin.java', 'mixin/ClientLevelDataMixin.java', 'mixin/MouseHandlerMixin.java',
    'mixin/render/ItemInHandRendererMixin.java', 'mixin/render/LightTextureMixin.java', 'mixin/render/LevelRendererMixin.java',
    'mixin/render/ScreenEffectRendererMixin.java', 'mixin/render/GameRendererMixin.java', 'mixin/render/LivingEntityRendererMixin.java',
    'mixin/gui/AbstractButtonMixin.java', 'mixin/gui/AbstractSliderButtonMixin.java', 'mixin/gui/ScreenThemeMixin.java',
    'mixin/gui/EditBoxMixin.java', 'mixin/gui/SelectionListMixin.java', 'mixin/gui/TooltipMixin.java',
    'util/AutoTest.java', 'SunClient.java', 'mixin/gui/TabButtonMixin.java', 'module/mods/MotionBlur.java',
    'hooks/HudAlpha.java', 'module/hud/ScoreboardHud.java', 'mixin/gui/GuiRenderStateMixin.java', 'mixin/gui/GuiRendererMixin.java',
    'module/mods/SkinLayers3D.java', 'mixin/render/PlayerModelMixin.java', 'mixin/render/PlayerModelAccess.java',
    'mixin/render/AvatarRendererMixin.java', 'mixin/render/ModelPartMixin.java',
    'ui/Preview.java', 'mixin/render/GuiSkinRendererMixin.java', 'cosmetic/HiGpu.java', 'mixin/render/GameRendererFrameMixin.java', 'hooks/PartyCommand.java', 'ui/PauseRadial.java',
}

SUBS = [
    (r'import net\.minecraft\.client\.gui\.GuiGraphics;', 'import net.minecraft.client.gui.GuiGraphicsExtractor;'),
    (r'\bnet\.minecraft\.client\.gui\.GuiGraphics\b(?!Extractor)', 'net.minecraft.client.gui.GuiGraphicsExtractor'),
    (r'\bGuiGraphics\b(?!Extractor)', 'GuiGraphicsExtractor'),
    (r'net\.minecraft\.client\.gui\.render\.state\.', 'net.minecraft.client.renderer.state.gui.'),
    (r'com\.mojang\.blaze3d\.pipeline\.RenderPipeline\b', 'com.mojang.renderpearl.api.pipeline.RenderPipeline'),
    (r'\.drawString\(', '.text('), (r'\.drawCenteredString\(', '.centeredText('),
    (r'\.renderItem\(', '.item('), (r'\.renderFakeItem\(', '.fakeItem('), (r'\.renderItemDecorations\(', '.itemDecorations('),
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
    (r'levelRenderer\.allChanged\(\)', 'levelRenderer.resetLevelRenderData()'),
    (r'net\.minecraft\.util\.Util\.getPlatform\(\)\.openFile\((\w+)\);', r'com.mojang.blaze3d.Blaze3D.openPath(\1.toPath());'),
    (r'public void render\(GuiGraphicsExtractor g, int (\w+), int (\w+), float (\w+)\)', r'public void extractRenderState(GuiGraphicsExtractor g, int \1, int \2, float \3)'),
    (r'public void renderBackground\(GuiGraphicsExtractor', 'public void extractBackground(GuiGraphicsExtractor'),
    (r'import net\.minecraft\.client\.model\.player\.PlayerModel;', 'import net.minecraft.client.model.Model;'),
    (r'\bPlayerModel (wide|slim|model)\b', r'Model.Simple \1'),
    (r'private PlayerModel wide, slim;', 'private Model.Simple wide, slim;'),
    (r'private PlayerModel meWide, meSlim;', 'private Model.Simple meWide, meSlim;'),
    (r'new PlayerModel\((mc\.getEntityModels\(\)\.bakeLayer\(ModelLayers\.\w+\)), (true|false)\)',
     r'new Model.Simple(\1, net.minecraft.client.renderer.rendertype.RenderTypes::entityTranslucent)'),
    (r'\.displayClientMessage\(([^;]*?), false\);', r'.sendSystemMessage(\1);'),
    (r'\.displayClientMessage\(([^;]*?), true\);', r'.sendOverlayMessage(\1);'),
    (r'\.getMainCamera\(\)', '.mainCamera()'),
    (r'getChat\(\)\.addMessage\(', 'getChat().addClientSystemMessage('),
    (r'parent\.render\(g, -1, -1, pt\)', 'parent.extractRenderState(g, -1, -1, pt)'),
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
