package com.hfrc.ottnavigator.uhdextreme.playback;

import com.hfrc.ottnavigator.uhdextreme.net.JsonValue;
import java.lang.ref.WeakReference;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/** Link only objects already parsed by XtreamClient. Never fetch, log or store a playlist on disk. */
public final class XtreamHints {
    private static final class Hint {
        final WeakReference<Object> identity;
        final float rate;
        Hint(Object stream,float fps) { identity=new WeakReference<>(stream); rate=fps; }
    }
    private static final Map<Integer,Hint> streams=new LinkedHashMap<Integer,Hint>() {
        protected boolean removeEldestEntry(Map.Entry<Integer,Hint> e) { return size()>32768; }
    };
    // Weak keys only. Closing the channel leaves no strong URL reference or durable ID.
    private static final Map<String,Float> current=new WeakHashMap<>();
    private static Set<String> base,extended;
    public static synchronized Set<String> optional(Set<String> keys) {
        if(keys!=base) {
            Set<String> next=new HashSet<>(keys);
            next.addAll(Arrays.asList(Rates.KEYS));
            next.addAll(Arrays.asList(Rates.CONTAINERS));
            extended=Collections.unmodifiableSet(next); base=keys;
        }
        return extended;
    }
    private static float read(Object obj,int depth) {
        if(!(obj instanceof JsonValue.Obj)) return 0;
        Map<?,?> fields=((JsonValue.Obj)obj).getFields();
        float rate=0;
        for(String key:Rates.KEYS) {
            Object v=fields.get(key);
            String text=v instanceof JsonValue.Str ? ((JsonValue.Str)v).getValue() :
                v instanceof JsonValue.Num ? ((JsonValue.Num)v).getRaw() : null;
            rate=Rates.merge(rate,Rates.parse(text));
        }
        if(depth<2) for(String key:Rates.CONTAINERS)
            rate=Rates.merge(rate,read(fields.get(key),depth+1));
        return rate;
    }
    public static void record(Object stream,Object object) {
        float rate=read(object,0);
        if(rate>0) synchronized(XtreamHints.class) {
            streams.put(System.identityHashCode(stream),new Hint(stream,rate));
        }
    }
    public static synchronized void bind(Object stream,String playback) {
        if(playback==null) return;
        Hint hint=streams.get(System.identityHashCode(stream));
        current.remove(playback);
        if(hint!=null && hint.identity.get()==stream) current.put(playback,hint.rate);
    }
    public static synchronized float lookup(String playback) {
        Float fps=current.get(playback);
        return fps==null ? 0 : fps;
    }
}
