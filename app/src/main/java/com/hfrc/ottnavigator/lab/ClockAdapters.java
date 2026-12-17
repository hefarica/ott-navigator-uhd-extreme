package com.hfrc.ottnavigator.lab;

import android.media.MediaCodec;
import android.os.Handler;
import android.os.Looper;
import android.view.Surface;
import androidx.media3.common.MimeTypes;
import androidx.media3.exoplayer.audio.AudioSink;
import androidx.media3.exoplayer.audio.ForwardingAudioSink;
import androidx.media3.exoplayer.mediacodec.ForwardingMediaCodecAdapter;
import androidx.media3.exoplayer.mediacodec.MediaCodecAdapter;
import java.nio.ByteBuffer;
import java.util.Arrays;

/** The audio head is sampled in the renderer call, on its owning thread.
 * Frame events use the timestamp from MediaCodec, not handler dispatch time. */
public final class ClockAdapters {
    private ClockAdapters(){}
    public static AudioSink audio(AudioSink delegate,OutputClocks clocks) {
        return new Sink(delegate,clocks);
    }
    public static MediaCodecAdapter.Factory codecs(MediaCodecAdapter.Factory base,OutputClocks clocks) {
        return config->{
            MediaCodecAdapter real=base.createAdapter(config);
            String mime=config.format.sampleMimeType;
            if(mime==null || !mime.startsWith("video/") || Looper.myLooper()==null)return real;
            return new Video(real,clocks);
        };
    }
    private static final class Sink extends ForwardingAudioSink {
        final OutputClocks clocks;
        Sink(AudioSink delegate,OutputClocks sink){super(delegate);clocks=sink;}
        @Override public void configure(AudioSink.AudioSinkConfig config) throws AudioSink.ConfigurationException {
            super.configure(config);
            clocks.outputFormat(!MimeTypes.AUDIO_RAW.equals(config.format.sampleMimeType));
        }
        @Override public boolean handleBuffer(ByteBuffer b,long pts,int count)
                throws AudioSink.InitializationException,AudioSink.WriteException {
            clocks.pcm.input(pts);
            return super.handleBuffer(b,pts,count);
        }
        @Override public long getCurrentPositionUs(boolean ended){
            long before=System.nanoTime(),head=super.getCurrentPositionUs(ended),end=System.nanoTime();
            if(!ended && head>=0 && end-before<=5000000L)clocks.audio(head,before+(end-before)/2);
            return head;
        }
        @Override public void handleDiscontinuity(){clocks.reset("audio_discontinuity");super.handleDiscontinuity();}
        @Override public void setOutputStreamOffsetUs(long us){clocks.reset("stream_offset");super.setOutputStreamOffsetUs(us);}
        @Override public void pause(){clocks.playing(false);super.pause();}
        @Override public void play(){super.play();clocks.playing(true);}
        @Override public void flush(){clocks.reset("audio_flush");super.flush();}
        @Override public void reset(){clocks.playing(false);super.reset();}
        @Override public void release(){clocks.playing(false);super.release();}
    }
    private static final class Video extends ForwardingMediaCodecAdapter {
        private final OutputClocks clocks;
        private final long id;
        private final long[] pts = new long[256];
        private final Handler handler;
        Video(MediaCodecAdapter real,OutputClocks owner) {
            super(real);clocks=owner;id=clocks.videoOpen();handler=new Handler(Looper.myLooper());
            Arrays.fill(pts,-1L);
            try { observe(null,handler); }
            catch(RuntimeException | LinkageError unavailable){clocks.callback(id,false);}
        }
        private void observe(OnFrameRenderedListener outer,Handler on){
            super.setOnFrameRenderedListener((adapter,p,n)->{
                if(p!=Long.MAX_VALUE && p>=0)clocks.rendered(id,p,n);
                if(outer!=null)outer.onFrameRendered(this,p,n);
            },on);
            clocks.callback(id,true);
        }
        @Override public void setOnFrameRenderedListener(OnFrameRenderedListener next,Handler on) {
            observe(next,on);
        }
        @Override public int dequeueOutputBufferIndex(MediaCodec.BufferInfo info){
            int index=super.dequeueOutputBufferIndex(info);
            if(index>=0 && index<pts.length)pts[index]=info.presentationTimeUs;
            return index;
        }
        @Override public void releaseOutputBuffer(int i,long ns){
            if(i>=0 && i<pts.length && pts[i]>=0){clocks.release(id,pts[i],ns);pts[i]=-1;}
            super.releaseOutputBuffer(i,ns);
        }
        @Override public void releaseOutputBuffer(int i,boolean render){
            if(i>=0 && i<pts.length)pts[i]=-1;
            super.releaseOutputBuffer(i,render);
        }
        @Override public void flush(){Arrays.fill(pts,-1);clocks.videoReset(id,false);super.flush();}
        @Override public void setOutputSurface(Surface output){clocks.videoReset(id,false);super.setOutputSurface(output);}
        @Override public void release(){clocks.videoReset(id,true);super.release();}
    }
}
