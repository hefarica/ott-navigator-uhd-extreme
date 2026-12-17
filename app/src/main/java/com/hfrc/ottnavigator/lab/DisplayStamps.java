package com.hfrc.ottnavigator.lab;

import android.opengl.EGL14;
import android.opengl.EGLDisplay;
import android.opengl.EGLSurface;

/** Final window only. No readback of pixels, no waits and no GL fences. */
public final class DisplayStamps {
    private static volatile OutputClocks active;
    private static volatile boolean nativeReady;
    private static final ThreadLocal<Queue> queue=new ThreadLocal<>();
    private static native int enable(long display,long surface);
    private static native long next(long display,long surface);
    private static native long stamp(long display,long surface,long frame,int route);
    static void attach(OutputClocks c) {active=c;}
    static void detach(OutputClocks c){if(active==c)active=null;}
    private static final class Queue {
        long display,surface,serial;
        int route,first,count;
        final long[] ids=new long[24], times=new long[24], submitted=new long[24];
        OutputClocks last;
        void bind(OutputClocks c,long token,long d,long s) {
            if(last==c && token==serial && d==display && s==surface)return;
            display=d; surface=s; serial=token; last=c;
            first=count=0;
            if(!nativeReady){System.loadLibrary("cristalclock");nativeReady=true;}
            route=enable(d,s);c.capability(route);
        }
        void poll(OutputClocks c){
            long now=System.nanoTime();
            for(int i=0;i<4 && count>0;i++){
                if(now-submitted[first]<8000000L)return;
                long presented=stamp(display,surface,ids[first],route);
                if(presented==-2 && now-submitted[first]<230000000L && count<ids.length)return;
                if(presented>0)c.display(serial,times[first],presented,route);
                first=(first+1)%ids.length;count--;
            }
        }
        void record(long id,long pts) {
            if(id<0 || count==ids.length)return;
            int i=(first+count++)%ids.length;
            ids[i]=id;times[i]=pts;submitted[i]=System.nanoTime();
        }
    }
    /** Invoked instead of the unique eglSwapBuffers call in the final output pass.
     * The original swap runs exactly once, even on unsupported firmware. */
    public static boolean swap(EGLDisplay d,EGLSurface s,long ptsUs) {
        OutputClocks c=active;
        long token=c==null?-1:c.token(),id=-1;
        Queue q=null;
        if(token>=0)try {
            q=queue.get();
            if(q==null){q=new Queue();queue.set(q);}
            q.bind(c,token,d.getNativeHandle(),s.getNativeHandle());
            if(q.route>0){q.poll(c);id=next(q.display,q.surface);}
        } catch(RuntimeException|LinkageError unsupported){
            if(q!=null)q.route=-5;
            c.capability(-5);
        }
        boolean ok=EGL14.eglSwapBuffers(d,s);
        long swapNs=System.nanoTime();
        if(ok && q!=null && id>=0)q.record(id,ptsUs);
        // Firmware without EGL_ANDROID_get_frame_timestamps (route<=0) has no display
        // clock. The codec's scheduled release time of the frame just handed to the
        // compositor is matched here: an approximate output clock, never a display stamp.
        if(ok && q!=null && q.route<=0)c.swapClock(token,ptsUs,swapNs);
        return ok;
    }
}
