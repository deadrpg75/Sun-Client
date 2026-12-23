package com.sunclient.mixin.render;

/** Rewind: the bits of entities a replay sets on its stand-ins (implemented by the mixins below). */
public final class RewindAccess {
    private RewindAccess() {}
    public interface Walk { float sun$position(); float sun$speed(); void sun$set(float position, float speed); }
    public interface Living { void sun$flag(int flag, boolean on); }
}
