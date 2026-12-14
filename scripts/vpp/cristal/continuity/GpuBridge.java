package com.hfrc.ottnavigator.uhdextreme.playback;

import android.os.SystemClock;

public final class GpuBridge {
    public static void sample(Object budget, Long cost,long limit) {
        Pressure.sample(budget,cost,limit,SystemClock.elapsedRealtime());
    }
    public static int drops(Object budget,int count) {
        return Pressure.drops(budget,count,SystemClock.elapsedRealtime());
    }
    public static boolean allow(Object budget) {
        return Pressure.allow(budget,SystemClock.elapsedRealtime());
    }
}
