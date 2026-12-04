package com.vortexclient.event;

import net.minecraft.client.renderer.entity.RendererLivingEntity;
import net.minecraft.entity.EntityLivingBase;

public class RenderLivingEvent<T extends EntityLivingBase> extends Event {
    public final T entity;
    public final RendererLivingEntity<T> renderer;
    public final double x, y, z;

    public RenderLivingEvent(T entity, RendererLivingEntity<T> renderer, double x, double y, double z) {
        this.entity = entity; this.renderer = renderer; this.x = x; this.y = y; this.z = z;
    }

    /** The name tag. */
    public static class Specials<T extends EntityLivingBase> extends RenderLivingEvent<T> {
        public Specials(T e, RendererLivingEntity<T> r, double x, double y, double z) { super(e, r, x, y, z); }

        /** After the name tag was drawn. */
        public static class Post<T extends EntityLivingBase> extends Specials<T> {
            public Post(T e, RendererLivingEntity<T> r, double x, double y, double z) { super(e, r, x, y, z); }
        }
    }
}
