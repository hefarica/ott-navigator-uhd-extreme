package cristal.voraz;

import android.net.Uri;
import androidx.media3.common.Format;
import androidx.media3.common.util.UriUtil;
import androidx.media3.datasource.*;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.hls.HlsManifest;
import androidx.media3.exoplayer.hls.playlist.HlsMediaPlaylist;
import androidx.media3.exoplayer.hls.playlist.HlsMediaPlaylist$SegmentBase;
import androidx.media3.exoplayer.dash.DashSegmentIndex;
import androidx.media3.exoplayer.dash.manifest.*;
import java.util.*;
import java.io.*;

/** Uses only snapshots already accepted by Media3. No manifest, key or playlist fetch of its own. */
final class Media implements DataSource$Factory {
    final Wire owner;
    final DataSource$Factory delegate;
    final LinkedHashMap<Segments.Part,DataSpec> recent=new LinkedHashMap<Segments.Part,DataSpec>();
    // In-memory only, bound to this manifest snapshot. Ambiguous ranges keep an unknown sequence.
    private final Map<Segments.Part,Long> sequenceByRange=new HashMap<Segments.Part,Long>();
    // Join only by identity of the DataSpec actually passed to the reader.
    // Never keep another strong reference to a signed address. A cloned or
    // reused request is not sufficient evidence of a unique transfer.
    private static final class Read {
        final java.lang.ref.WeakReference<DataSpec> request;
        final Control.Cursor cursor;
        Read(DataSpec s, Control.Cursor c){request=new java.lang.ref.WeakReference<>(s);cursor=c;}
    }
    private final ArrayDeque<Read> reads=new ArrayDeque<>();
    private void remember(DataSpec s,Control.Cursor c){
        if(c==null)return;
        synchronized(reads){
            if(reads.size()==96)reads.removeFirst();
            reads.addLast(new Read(s,c));
        }
    }
    long[] receipt(DataSpec s){
        Control.Cursor unique=null;
        synchronized(reads){
            for(Read r:reads)if(r.request.get()==s){
                if(unique!=null)return null;
                unique=r.cursor;
            }
        }
        return unique==null?null:owner.policy.ledger.receipt(unique);
    }
    Media(Wire w,DataSource$Factory data){owner=w;delegate=data;}
    public DataSource createDataSource(){return new Source();}
    static Segments.Part key(DataSpec request){
        return new Segments.Part(request.uri.toString(),request.position,request.length,0);
    }
    static boolean safe(DataSpec template,Segments.Part p){
        Uri dest=Uri.parse(p.path);
        return template.httpMethod==1&&template.httpBody==null&&template.uri.getScheme()!=null&&
            ("https".equals(dest.getScheme())||"http".equals(dest.getScheme()))&&
            template.uri.getScheme().equals(dest.getScheme())&&dest.getAuthority()!=null&&
            dest.getAuthority().equals(template.uri.getAuthority())&&p.start>=0&&p.length!=0&&p.length>=-1&&
            (p.length==-1||p.start<=Long.MAX_VALUE-p.length)&&p.seconds>0;
    }
    void publish(ExoPlayer ex,Format f,long now){
        if(owner.policy.closed)return;
        Object manifest=ex.getCurrentManifest();
        List<Segments.Part> parts=new ArrayList<Segments.Part>();
        if(f!=null && f.drmInitData==null){
            if(manifest instanceof HlsManifest){
                HlsMediaPlaylist list=((HlsManifest)manifest).mediaPlaylist;
                if(list!=null){
                    List<?> advertised=list.segments;
                    int start=Math.max(0,advertised.size()-1024);
                    int sequence=Integer.MIN_VALUE;
                    for(int i=start;i<advertised.size();i++){
                        HlsMediaPlaylist$SegmentBase p=(HlsMediaPlaylist$SegmentBase)advertised.get(i);
                        if(sequence!=p.relativeDiscontinuitySequence){parts.clear();sequence=p.relativeDiscontinuitySequence;}
                        if(p.hasGapTag||p.drmInitData!=null||p.fullSegmentEncryptionKeyUri!=null){
                            parts.clear();continue;
                        }
                        parts.add(new Segments.Part(UriUtil.resolve(list.baseUri,p.url),p.byteRangeOffset,p.byteRangeLength,p.durationUs*1e-6,list.mediaSequence+i));
                    }
                }
            }else if(manifest instanceof DashManifest)dash((DashManifest)manifest,ex,f,parts);
        }
        int at=-1;DataSpec req=null;
        synchronized(recent){
            sequenceByRange.clear();
            for(Segments.Part part:parts){
                if(sequenceByRange.containsKey(part))sequenceByRange.put(part,-1L);
                else sequenceByRange.put(part,part.seq);
            }
            if(owner.policy.permits<=1)return;
            for(int i=parts.size()-1;i>=0;i--){
                DataSpec candidate=recent.get(parts.get(i));
                if(candidate!=null){at=i;req=candidate;break;}
            }
        }
        final DataSpec template=req;
        ArrayList<Segments.Part> future=new ArrayList<Segments.Part>();
        if(at>=0){
            double span=0;
            for(int i=at+1;i<parts.size() && span<owner.policy.target();i++){
                Segments.Part next=parts.get(i);
                if(!safe(template,next)||next.overlaps(key(template)))break;
                future.add(next);span+=next.seconds;
            }
        }
        owner.tasks.plan(future,new Segments.Factory(){
            public Segments.Input make(Segments.Part p){
                DataSpec spec=template.buildUpon().setUri(p.path).setPosition(p.start).setLength(p.length).build();
                return new Fetch(spec);
            }
        },now);
    }
    static void dash(DashManifest m,ExoPlayer ex,Format track,List<Segments.Part> out){
        int pi=ex.getCurrentPeriodIndex();
        if(pi<0||pi>=m.getPeriodCount()||track.id==null)return;
        Period period=m.getPeriod(pi);
        long duration=m.getPeriodDurationUs(pi);
        for(Object item:period.adaptationSets){
            AdaptationSet set=(AdaptationSet)item;
            if(set.type!=2)continue;
            for(Object value:set.representations){
                Representation rep=(Representation)value;
                List<?> origins=rep.baseUrls;
                if(!track.id.equals(rep.format.id)||rep.format.drmInitData!=null||origins.size()!=1)continue;
                DashSegmentIndex idx=rep.getIndex();
                if(idx==null)return;
                long now=System.currentTimeMillis()*1000L;
                long first=idx.getFirstAvailableSegmentNum(duration,now);
                long count=idx.getAvailableSegmentCount(duration,now);
                if(count<=0||count>Long.MAX_VALUE-first)return;
                long from=Math.max(first,idx.getSegmentNum(Math.max(0,ex.getContentPosition()*1000L),duration)-4);
                if(m.dynamic && m.availabilityStartTimeMs>0){
                    long head=(System.currentTimeMillis()-m.availabilityStartTimeMs-period.startMs)*1000;
                    from=Math.max(first,idx.getSegmentNum(Math.max(0,head-(long)((2*180+30)*1000000L)),duration));
                }
                String base=((BaseUrl)origins.get(0)).url;
                for(long i=from;i<first+count && out.size()<2048;i++){
                    long us=idx.getDurationUs(i,duration);
                    if(us<=0)break;
                    if(m.dynamic && m.availabilityStartTimeMs>0 &&
                         idx.getTimeUs(i)+us>(System.currentTimeMillis()-m.availabilityStartTimeMs-period.startMs)*1000)break;
                    RangedUri r=idx.getSegmentUrl(i);
                    out.add(new Segments.Part(r.resolveUriString(base),r.start,r.length,us*1e-6,i));
                }
                return;
            }
        }
    }
    final class Fetch implements Segments.Input {
        final DataSpec spec;
        DataSource src;
        Fetch(DataSpec spec){this.spec=spec;}
        public long open()throws IOException{
            src=delegate.createDataSource();
            return src.open(spec);
        }
        public Object headers(){return src.getResponseHeaders();}
        public Object uri(){return src.getUri();}
        public int read(byte[] bytes)throws IOException{return src.read(bytes,0,bytes.length);}
        public void close(){if(src!=null)try{src.close();}catch(Exception ignored){}}
    }
    final class Source implements DataSource{
        final List<TransferListener> listeners=new ArrayList<TransferListener>();
        DataSource direct;
        Segments.Job hit;
        Segments.Part part;
        DataSpec spec;
        boolean started,media;
        Control.Cursor cursor;
        public void addTransferListener(TransferListener l){
            if(!listeners.contains(l))listeners.add(l);
            if(direct!=null)direct.addTransferListener(l);
        }
        public long open(DataSpec s)throws IOException{
            close();
            if(owner.policy.closed||owner!=Wire.current)throw new InterruptedIOException("retired generation");
            spec=s;part=key(s);
            String path=s.uri.getLastPathSegment();
            String name=path==null?"":path.toLowerCase(Locale.ROOT);
            media=!name.endsWith(".m3u8")&&!name.endsWith(".mpd")&&!name.endsWith(".key")&&!name.startsWith("init");
            hit=owner.tasks.begin(part);
            if(hit!=null && (s.httpMethod!=1||s.httpBody!=null||!hit.part.equals(part)||hit.input instanceof Fetch&&
                !((Fetch)hit.input).spec.httpRequestHeaders.equals(s.httpRequestHeaders))){
                owner.tasks.finish(part,hit);hit=owner.tasks.begin(part);
            }
            if(media)synchronized(recent){
                recent.remove(part);recent.put(part,s);
                if(recent.size()>32)recent.remove(recent.keySet().iterator().next());
            }
            try{
                if(hit==null){
                    if(media)synchronized(recent){
                        Long seq=sequenceByRange.get(part);
                        cursor=owner.policy.ledger.open(seq==null?-1:seq);
                    }
                    if(media)remember(s,cursor);
                    direct=delegate.createDataSource();
                    for(TransferListener l:listeners)direct.addTransferListener(l);
                    return direct.open(s);
                }
                for(TransferListener l:listeners)l.onTransferInitializing(this,s,false);
                hit.awaitOpen();started=true;
                if(media)remember(s,hit.cursor);
                for(TransferListener l:listeners)l.onTransferStart(this,s,false);
                return hit.done?hit.count:hit.expected;
            }catch(IOException ex){close();throw ex;}
            catch(RuntimeException ex){close();throw ex;}
        }
        public Uri getUri(){return hit!=null?(Uri)hit.uri:direct==null?null:direct.getUri();}
        public Map getResponseHeaders(){return hit!=null&&hit.headers!=null?(Map)hit.headers:
                direct==null?Collections.emptyMap():direct.getResponseHeaders();}
        public int read(byte[] bytes,int off,int len)throws IOException{
            int n=hit==null?direct.read(bytes,off,len):hit.read(bytes,off,len);
            if(n>0){
                if(hit!=null)for(TransferListener l:listeners)l.onBytesTransferred(this,spec,false,n);
                if(media){
                    if(hit==null){
                        owner.received.addAndGet(n);
                        owner.policy.ledger.receive(cursor,n);
                        owner.policy.ledger.serve(cursor,n,false);
                    }
                    owner.sent.addAndGet(n);
                }
            }
            return n;
        }
        public void close()throws IOException{
            try{
                if(direct!=null)direct.close();
                if(started)for(TransferListener l:listeners)l.onTransferEnd(this,spec,false);
            }finally{
                if(part!=null)owner.tasks.finish(part,hit);
                part=null;spec=null;started=false;direct=null;hit=null;cursor=null;
            }
        }
    }
}
