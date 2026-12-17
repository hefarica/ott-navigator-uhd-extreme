package com.hfrc.ottnavigator.lab;

/** Application-thread state machine. The serial identifies the attempt, including a
 * reconnect to the identical URI. Generation alone can repeat after a service restart. */
public final class ZapLedger {
    private long serial;
    long generation = -1, requestMs = -1, selectionMs = -1, boundMs = -1, renderedMs = -1;
    long superseded, rejected, selections, commits;
    int reopenings;
    String id;

    void close() {
        serial++;
        id = null;
        generation = requestMs = selectionMs = boundMs = renderedMs = -1;
        reopenings = 0;
    }
    private boolean pending() { return id != null && renderedMs < 0; }
    long serial() { return serial; }

    void request(long gen, long now, boolean resume) {
        if (!resume || id == null) {
            if (pending()) superseded++;
            selectionMs = now;
            reopenings = 0;
            selections++;
        } else {
            if (!pending()) selectionMs = now;
            reopenings++;
        }
        generation = gen;
        requestMs = now;
        boundMs = renderedMs = -1;
        id = "cz:" + (++serial);
    }

    boolean bind(long gen, long now) {
        if (id == null || generation != gen || boundMs >= 0 || now < requestMs) return false;
        boundMs = now;
        return true;
    }
    boolean owns(String event) {
        return boundMs >= 0 && id != null && id.equals(event);
    }
    boolean frame(String event, String active, long stamp, long now) {
        if (!owns(event) || !owns(active) || stamp < boundMs || stamp > now || !pending()) {
            rejected++;
            return false;
        }
        renderedMs = stamp;
        commits++;
        return true;
    }
    boolean fault(String active, long time, boolean sameError) {
        return boundMs >= 0 && sameError && time >= boundMs &&
            (active == null || owns(active));
    }
    String phase() {
        return id == null ? "CLOSED" : boundMs < 0 ? "QUEUED" :
            renderedMs < 0 ? "OPENING" : "FIRST_FRAME";
    }
    long firstMs() {
        return renderedMs < 0 ? -1 : renderedMs - selectionMs;
    }
}
