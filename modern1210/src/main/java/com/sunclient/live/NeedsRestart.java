package com.sunclient.live;

/** A mod that can't join or leave a running game; the message says why. */
public final class NeedsRestart extends Exception {
    public NeedsRestart(String why) { super(why); }
    public NeedsRestart(String why, Throwable cause) { super(why, cause); }
}
