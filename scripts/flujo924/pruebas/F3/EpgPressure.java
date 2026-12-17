package com.hfrc.ottnavigator.uhdextreme.epg;

import java.nio.charset.StandardCharsets;
import java.io.*;
import java.util.*;

public final class EpgPressure {
    private static final int CHANNELS=28000;
    private static final long LENGTH=200L*1024*1024;
    private static final class Following extends InputStream {
        long sent;
        int channels,programmes,offset;
        byte[] next = "<tv>".getBytes(StandardCharsets.US_ASCII);
        static final String detail="Contenido de prueba generado localmente. ".repeat(6);
        private boolean advance() {
            if (offset < next.length) return true;
            if (sent>=LENGTH) return false;
            if (channels<CHANNELS) {
                int i=channels++;
                next=("<channel id='s"+i+"'><display-name>Canal Zona "+i+" HD</display-name></channel>")
                        .getBytes(StandardCharsets.US_ASCII);
            } else if (LENGTH-sent<1024) {
                next=(" ".repeat((int)(LENGTH-sent-5))+"</tv>").getBytes(StandardCharsets.US_ASCII);
            } else {
                int index=programmes++, channel=index%CHANNELS, block=index/CHANNELS;
                int begin = block%22;
                String from=(begin<10?"0":"")+begin;
                String to=(begin+1<10?"0":"")+(begin+1);
                next=("<programme channel='s"+channel+"' start='20261216"+from+"0000 -0500' stop='20261216"
                    +to+"0000 -0500'><title>Partido "+index+"&nbsp;en vivo</title><desc>"+detail+
                    "</desc><category>Copa</category><episode-num>12.1</episode-num></programme>").getBytes(StandardCharsets.US_ASCII);
            }
            offset=0;
            return true;
        }
        @Override public int read() {
            if (!advance()) return -1;
            sent++;
            return next[offset++] & 255;
        }
        @Override public int read(byte[] buffer,int pos,int requested) {
            int n=0;
            while (n<requested && advance()) {
                int size=Math.min(requested-n,next.length-offset);
                System.arraycopy(next,offset,buffer,pos+n,size);
                n+=size; offset+=size; sent+=size;
            }
            return n>0?n:-1;
        }
    }

    private static final class Sink implements EpgParser.Sink {
        private int channels,programmes;
        @Override public void channel(String id,List<String> names,String icon) {
            if (names.size()!=1) throw new IllegalStateException();
            channels++;
        }
        @Override public void programme(String channel,long start,long stop,String title,String desc,
                                        String category,String episode,String icon) {
            if (stop-start!=3600 || !title.endsWith(" en vivo") || !"Copa".equals(category))
                throw new IllegalStateException("invalid programme");
            programmes++;
        }
    }
    public static void main(String[] args) throws Exception {
        Following stream=new Following();
        Sink sink=new Sink();
        EpgParser.Stats stats=EpgParser.parse(stream,sink);
        if (stats.bytes!=LENGTH || stats.channels!=CHANNELS || stats.programmes!=stream.programmes ||
                stats.channels!=sink.channels || stats.programmes!=sink.programmes || stats.badTimes!=0)
            throw new AssertionError();
        System.out.println("PASS XMLTV bytes="+stats.bytes+" channels="+stats.channels+" programmes="+stats.programmes
            +" badTimes="+stats.badTimes+" parserMs="+stats.fetchMs+" Java="+System.getProperty("java.version"));
        File file=new File("/proc/self/status");
        if (file.isFile()) try (BufferedReader status=new BufferedReader(new FileReader(file))) {
            String row;
            while ((row=status.readLine())!=null) {
                if (!row.startsWith("VmHWM:")) continue;
                long rss=Long.parseLong(row.trim().split("\\s+")[1])*1024L;
                System.out.println("peakRssBytes="+rss+" source=proc-self-status-VmHWM");
                if (rss>=120000000) throw new AssertionError("RSS threshold");
                return;
            }
        }
        System.out.println("peakRssBytes=unavailable");
    }
}
