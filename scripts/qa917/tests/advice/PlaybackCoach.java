package com.hfrc.ottnavigator.uhdextreme.playback;
public final class PlaybackCoach {
    public static final PlaybackCoach INSTANCE = new PlaybackCoach();
    public volatile CoachOptions options;
    public CoachOptions getOptions(){ return options; }
}
