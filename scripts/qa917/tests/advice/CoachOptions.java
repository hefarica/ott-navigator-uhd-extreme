package com.hfrc.ottnavigator.uhdextreme.playback;
public final class CoachOptions {
    private final String url, key;
    private final boolean active;
    public CoachOptions(String url, String key, boolean active) {
        this.url = url; this.key = key; this.active = active;
    }
    public boolean getInference(){ return active; }
    public String getKey(){ return key; }
    public String getModel(){ return "mock"; }
    public String getUrl(){ return url; }
}
