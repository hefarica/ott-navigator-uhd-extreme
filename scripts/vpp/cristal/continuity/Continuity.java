package com.hfrc.ottnavigator.uhdextreme.playback;

import java.net.ProtocolException;
import java.util.regex.Pattern;

/** No Android clocks or networking. All times except PTS are monotonic milliseconds. */
public final class Continuity {
    public static final long FROZEN_MS = 2000, SWITCH_MS = 350;
    private static final Pattern PROXY = Pattern.compile(
        "(?i)(?:HTTP_PROXY_AUTH\\s*\\(407\\)|(?:HTTP(?:/\\d(?:\\.\\d)?)?|response code)\\s*[:=]?\\s*407\\b|\\b407\\s+proxy authentication required)");
    public static boolean proxy(Throwable failure, Integer status) {
        if (status != null && status == 407) return true;
        for (int i=0; i<12 && failure!=null; i++,failure=failure.getCause()) {
            String msg = failure.getMessage();
            if (failure instanceof ProtocolException && msg != null && PROXY.matcher(msg).find()) return true;
        }
        return false;
    }
    public static boolean closed(String reason) {
        return "eof".equals(reason) || "read".equals(reason) || "io".equals(reason);
    }
    public static boolean canPrepare(boolean closed, long now, long due, long backoff,
                                     long reserve, int open, boolean hasPts, boolean online) {
        return closed && open==0 && reserve>SWITCH_MS && hasPts && online && now>=due && now>=backoff;
    }
    public static boolean switchNow(long reserve, long lastMovement, long now) {
        return reserve<=SWITCH_MS || now-lastMovement>=FROZEN_MS;
    }
    public static final int NONE=0, STARVED=1, VIDEO=2, STALLED=3, RECOVERED=4;
    public static final class Progress {
        private long generation, last, position, time;
        private int frames=-1, audio;
        private boolean alerted, audioMoving;
        public void clear() { frames=-1; alerted=false; audioMoving=false; }
        public int sample(long id, long now, boolean eligible, long pos, int video, int sound, long buffer) {
            if (!eligible || video<0 || pos<0) { clear(); return NONE; }
            int result=NONE;
            if (frames<0 || id!=generation || now<time || now-time>5000 || pos<position ||
                pos-position>Math.max(2500,3*(now-time)) || frames>video || (audio>=0 && sound>=0 && sound<audio)) {
                clear(); last=now;
            } else if (video>frames) {
                if (alerted) result=RECOVERED;
                clear(); last=now;
            } else {
                audioMoving |= (sound>=0 && audio>=0 && sound>audio) || pos>position;
                if (!alerted && now-last>=FROZEN_MS) {
                    alerted=true;
                    result=buffer==0 ? STARVED : audioMoving ? VIDEO : STALLED;
                }
            }
            generation=id; time=now; frames=video; position=pos; audio=sound;
            return result;
        }
    }
    private Continuity() {}
}
