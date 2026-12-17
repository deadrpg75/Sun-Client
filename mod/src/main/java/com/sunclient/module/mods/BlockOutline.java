package com.sunclient.module.mods;

import com.sunclient.module.Category;
import com.sunclient.module.Module;
import com.sunclient.module.setting.BoolSetting;
import com.sunclient.module.setting.ColorSetting;
import com.sunclient.module.setting.NumberSetting;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.MovingObjectPosition;
import org.lwjgl.opengl.GL11;

/** Custom block selection box: colour, thickness and an optional fill. */
public class BlockOutline extends Module {
    public static BlockOutline INSTANCE;
    public final BoolSetting fill = add(new BoolSetting("Block overlay", true));
    public final ColorSetting fillColor = add(new ColorSetting("Overlay color", 0xFFFFFFFF));
    public final NumberSetting fillOpacity = add(new NumberSetting("Overlay opacity", 25, 5, 80, 5, "%"));
    public final BoolSetting outline = add(new BoolSetting("Outline", true));
    public final ColorSetting color = add(new ColorSetting("Outline color", 0xFFFFFFFF));
    public final NumberSetting thickness = add(new NumberSetting("Thickness", 2, 1, 6, 0.5, "px"));
    public final NumberSetting opacity = add(new NumberSetting("Outline opacity", 70, 10, 100, 5, "%"));

    public BlockOutline() {
        super("Highlight", "Block overlay and outline", Category.MODS, false);
        withId("block_outline");
        INSTANCE = this;
    }

    /** Draws the box; returns false to let vanilla draw it. */
    public boolean draw(EntityPlayer player, MovingObjectPosition mop, float pt) {
        if (mop == null || mop.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK) return false;
        BlockPos pos = mop.getBlockPos();
        Block block = mc.theWorld.getBlockState(pos).getBlock();
        if (block.getMaterial() == Material.air || !mc.theWorld.getWorldBorder().contains(pos)) return true;
        block.setBlockBoundsBasedOnState(mc.theWorld, pos);
        double x = player.lastTickPosX + (player.posX - player.lastTickPosX) * pt;
        double y = player.lastTickPosY + (player.posY - player.lastTickPosY) * pt;
        double z = player.lastTickPosZ + (player.posZ - player.lastTickPosZ) * pt;
        AxisAlignedBB box = block.getSelectedBoundingBox(mc.theWorld, pos).expand(0.002, 0.002, 0.002).offset(-x, -y, -z);
        int c = color.argb();
        float r = (c >> 16 & 255) / 255f, g = (c >> 8 & 255) / 255f, b = (c & 255) / 255f;

        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
        GlStateManager.disableTexture2D();
        GlStateManager.depthMask(false);
        if (fill.on()) {
            int f = fillColor.argb();
            GlStateManager.color((f >> 16 & 255) / 255f, (f >> 8 & 255) / 255f, (f & 255) / 255f, fillOpacity.getFloat() / 100f);
            fillBox(box);
        }
        if (outline.on()) {
            GL11.glLineWidth(thickness.getFloat());
            GlStateManager.color(r, g, b, opacity.getFloat() / 100f);
            RenderGlobal.drawSelectionBoundingBox(box);
        }
        GlStateManager.depthMask(true);
        GlStateManager.enableTexture2D();
        GlStateManager.disableBlend();
        GL11.glLineWidth(1f);
        return true;
    }

    private static void fillBox(AxisAlignedBB b) {
        Tessellator t = Tessellator.getInstance();
        WorldRenderer w = t.getWorldRenderer();
        w.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION);
        double[][] f = {
                {b.minX, b.minY, b.minZ, b.maxX, b.minY, b.minZ, b.maxX, b.minY, b.maxZ, b.minX, b.minY, b.maxZ},
                {b.minX, b.maxY, b.minZ, b.minX, b.maxY, b.maxZ, b.maxX, b.maxY, b.maxZ, b.maxX, b.maxY, b.minZ},
                {b.minX, b.minY, b.minZ, b.minX, b.maxY, b.minZ, b.maxX, b.maxY, b.minZ, b.maxX, b.minY, b.minZ},
                {b.minX, b.minY, b.maxZ, b.maxX, b.minY, b.maxZ, b.maxX, b.maxY, b.maxZ, b.minX, b.maxY, b.maxZ},
                {b.minX, b.minY, b.minZ, b.minX, b.minY, b.maxZ, b.minX, b.maxY, b.maxZ, b.minX, b.maxY, b.minZ},
                {b.maxX, b.minY, b.minZ, b.maxX, b.maxY, b.minZ, b.maxX, b.maxY, b.maxZ, b.maxX, b.minY, b.maxZ},
        };
        for (double[] q : f) for (int i = 0; i < 12; i += 3) w.pos(q[i], q[i + 1], q[i + 2]).endVertex();
        t.draw();
    }
}
