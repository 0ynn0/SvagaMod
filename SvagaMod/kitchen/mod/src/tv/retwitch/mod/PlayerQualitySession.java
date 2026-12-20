package tv.retwitch.mod;

import java.lang.ref.WeakReference;

/** A manual choice belongs to the theatre across IVS reloads, pauses and PiP. */
final class PlayerQualitySession {
    private WeakReference<Object> theatre = new WeakReference<>(null);
    private String menuValue;
    private String selected;
    private WeakReference<Object> pipPlayer;

    synchronized void theatre(Object next) {
        if (theatre.get() == next && next != null) return;
        if (next != null || theatre.get() != null) theatre = new WeakReference<>(next);
        menuValue = selected = null;
        pipPlayer = null;
    }

    /** A switch to a network with no default must still allow changing an existing override. */
    boolean tracksMenu(int networkDefault) {
        return networkDefault != 0 || selected() != null;
    }

    /** Opening the menu again discards any unconfirmed choice. */
    synchronized String opened(String name) {
        menuValue = name;
        return name;
    }

    synchronized boolean apply(String name) {
        String initial = menuValue;
        menuValue = null;
        if (theatre.get() == null || initial == null || initial.equals(name)
                || name == null || name.isEmpty() || "audio_only".equals(name)) return false;
        selected = name;
        return true;
    }

    synchronized void enterPip(Object player, int available) {
        pipPlayer = player != null && theatre.get() != null && available >= 720 ? new WeakReference<>(player) : null;
    }

    /** One refresh per PiP visit. Only a new entry with HD available can arm it again. */
    synchronized boolean recoverAfterPip(Object player, int available, int unavailable) {
        if (player == null || pipPlayer == null || pipPlayer.get() != player || theatre.get() == null
                || available <= 0 || available > 360 || unavailable < 720) return false;
        pipPlayer = null;
        return true;
    }

    synchronized String selected() { return theatre.get() == null ? null : selected; }
}
