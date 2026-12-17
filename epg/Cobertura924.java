package com.hfrc.ottnavigator.uhdextreme.epg;

import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.io.*;
import java.util.*;

/** Local comparison with the same Java parser and name index compiled for Cristal. */
public final class Cobertura924 {
    static String text(DataInputStream in) throws Exception {
        int n=in.readInt();
        if(n<0 || n>65536) throw new IOException();
        byte[] v=new byte[n];in.readFully(v);
        return new String(v,StandardCharsets.UTF_8);
    }
    public static void main(String[] args) {
        try {run(args);}
        catch(EpgParser.Failure failure) {
            System.out.println("{\"error\":\""+failure.code+"\"}");System.exit(2);
        } catch(Exception failure){System.out.println("{\"error\":\"local_reader\"}");System.exit(3);}
    }
    static void run(String[] args) throws Exception {
        long now=Long.parseLong(args[1]);
        GuidePolicy.Index index=new GuidePolicy.Index();
        Set<String> active=new HashSet<>(),live=new HashSet<>(),ids=new HashSet<>();
        Map<String,Integer> horizon=new HashMap<>();
        EpgParser.Stats stats;
        try(InputStream source=Files.newInputStream(Path.of(args[0]))){
            stats=EpgParser.parse(source,new EpgParser.Sink() {
                public void channel(String id,List<String> names,String icon){
                    ids.add(id);index.add(id,names);
                }
                public void programme(String id,long start,long stop,String t,String d,String c,String e,String icon){
                    if(start<now+43200L && stop>now)active.add(id);
                    if(start<=now&&stop>now)live.add(id);
                    if(start<now+86400L && stop>now) horizon.merge(id,(int)Math.min(stop-now,86400L),Math::max);
                }
            });
        }
        DataInputStream in=new DataInputStream(new BufferedInputStream(System.in));
        int size=in.readInt(),m3u=in.readInt();
        if(size<0 || size>500000 || m3u<0 || m3u>33554432)throw new IOException();
        GuidePolicy.Playlist list=new GuidePolicy.Playlist();
        if(m3u>0){
            byte[] bytes=new byte[m3u];in.readFully(bytes);
            EpgPlaylist.parse(new ByteArrayInputStream(bytes),list::add);
        }
        int hit=0,nowHit=0,mapped=0,panel=0,tvg=0,name=0,edge=0;
        for(int i=0;i<size;i++){
            int key=in.readInt();
            String id=text(in),title=text(in);
            String pick=index.resolve(id,null,null);
            if(pick!=null)panel++;
            else{
                pick=index.resolve(null,list.lookup(key,title),null);
                if(pick!=null)tvg++;
                else {pick=index.resolve(null,null,title);if(pick!=null)name++;}
            }
            if(pick==null)continue;
            mapped++;
            if(live.contains(pick))nowHit++;
            if(active.contains(pick))hit++;
            if(horizon.getOrDefault(pick,0)>=21600)edge++;
        }
        System.out.printf(Locale.ROOT,"{\"channels\":%d,\"unique_channels\":%d,\"programmes\":%d,\"bad_times\":%d,\"bytes\":%d,\"parser_ms\":%d,\"total\":%d,\"mapped\":%d,\"unmapped\":%d,\"by_epg_id\":%d,\"by_tvg\":%d,\"by_name\":%d,\"covered_12h\":%d,\"covered_now\":%d,\"last_stop_ge_6h\":%d,\"meets_80_pct\":%b}%n",
            stats.channels,ids.size(),stats.programmes,stats.badTimes,stats.bytes,stats.fetchMs,size,mapped,size-mapped,panel,tvg,name,hit,nowHit,edge,size>0 && 5L*hit>=4L*size);
    }
}
