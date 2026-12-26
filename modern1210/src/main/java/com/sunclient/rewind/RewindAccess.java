package com.sunclient.rewind;

/** Rewind: the bits of entities a replay sets on its stand-ins (implemented by the mixins below). */
public final class RewindAccess {
    private RewindAccess() {}
    public interface Walk { float sun$position(); float sun$speed(); void sun$set(float position, float speed); }
    public interface Living { void sun$flag(int flag, boolean on); }

    /** MouseHandler: lock the mouse without closing the screen; the replay takes the movement. */
    public interface Mouse { void sun$lock(boolean on); }
}
