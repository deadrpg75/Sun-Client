package com.sunclient.server;

/** Something a player can't do; the message is shown to them. */
final class Refused extends RuntimeException {
    Refused(String message) { super(message, null, false, false); }
}
