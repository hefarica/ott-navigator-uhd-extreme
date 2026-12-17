package com.hfrc.ottnavigator.lab;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.concurrent.Executor;
import org.json.JSONObject;

/**
 * Bounded, app-private trace. One lab worker handles serialization, rotation,
 * logging and export. Only offer() runs on the player's application looper.
 * Input is the clock decision (numbers and closed enums), never a URL or a
 * player/event object. Counters distinguish backpressure from storage errors.
 */
public final class AvTrace {
    public interface Folder { File get(); }
    public interface Log { void write(String row); }
    private static final String NAME="Cristal-923-Flujo.jsonl";
    private static final int MAX_QUEUE=128, BATCH=16;
    private final ArrayDeque<JSONObject> pending=new ArrayDeque<>();
    private final Executor worker;
    private final Folder folder;
    private final Log log;
    private final long maxBytes;
    private boolean scheduled,initialized;
    private File current,prior;
    private long dropped;
    private volatile long errors,rotations;

    public AvTrace(Executor worker, Folder folder, Log log){this(worker,folder,log,4L*1024*1024);}
    AvTrace(Executor worker, Folder folder, Log log,long maxBytes){
        this.worker=worker;this.folder=folder;this.log=log;this.maxBytes=maxBytes;
    }
    public synchronized long dropped(){return dropped;}
    public long errors(){return errors;}
    public long rotations(){return rotations;}
    public synchronized void offer(JSONObject row){
        if(pending.size()>=MAX_QUEUE){pending.removeFirst();dropped++;}
        pending.addLast(row);
        if(!scheduled)submit();
    }
    private void submit(){
        scheduled=true;
        try{worker.execute(this::run);}
        catch(RuntimeException rejected){dropped+=pending.size();pending.clear();scheduled=false;}
    }
    private void run(){
        try{drain(BATCH);}
        finally{synchronized(this){if(pending.isEmpty())scheduled=false;else submit();}}
    }
    private void drain(int limit){
        StringBuilder lines=new StringBuilder();
        for(int i=0;i<limit;i++){
            JSONObject row;
            synchronized(this){row=pending.pollFirst();}
            if(row==null)break;
            try{
                String value=row.toString();
                if(value==null){errors++;continue;}
                lines.append(value).append('\n');
                log.write(value);
            }catch(RuntimeException ignored){errors++;}
        }
        if(lines.length()==0)return;
        try{
            if(!initialized){
                File dir=folder.get();
                current=new File(dir,NAME);prior=new File(dir,NAME+".1");
                // A new process starts a fresh session. Never include older sessions on export.
                if(prior.exists()&&!prior.delete())throw new IOException();
                if(current.exists()&&!current.delete())throw new IOException();
                initialized=true;
            }
            byte[] bytes=lines.toString().getBytes(StandardCharsets.UTF_8);
            if(current.length()+bytes.length>maxBytes){
                if(prior.exists()&&!prior.delete())throw new IOException();
                if(!current.renameTo(prior))throw new IOException();
                rotations++;
            }
            try(FileOutputStream out=new FileOutputStream(current,true)){out.write(bytes);}
        }catch(IOException|RuntimeException ignored){errors++;}
    }
    /** Must run on the same serial lab worker as run(). */
    public void export(Writer writer)throws IOException{
        drain(MAX_QUEUE);
        if(!initialized)return;
        for(File file:new File[]{prior,current}){
            if(!file.isFile())continue;
            try(BufferedReader in=new BufferedReader(new InputStreamReader(
                    new FileInputStream(file),StandardCharsets.UTF_8))){
                String line;
                while((line=in.readLine())!=null){
                    if(line.startsWith("{")&&line.endsWith("}")){
                        writer.write(line);writer.write('\n');
                    }
                }
            }
        }
    }
}
