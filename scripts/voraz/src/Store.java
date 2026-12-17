package cristal.voraz;

import java.io.*;
import java.util.ArrayDeque;
import java.util.concurrent.Semaphore;

/** Only media payloads. Files have random names. No URL, manifest or account ever goes to disk. */
final class Store {
    static final Semaphore WRITER=new Semaphore(1,true);
    static final long HEADROOM=128L*1024*1024;
    static final int PAGE=1024*1024;
    private final File root;
    private final ArrayDeque<File> pages=new ArrayDeque<File>();
    private RandomAccessFile input,output;
    private int readPos,writePos;
    private long amount;
    private boolean closed;
    Store(File dir){root=dir;}
    static void space(File dir)throws IOException{
        if(dir==null || !dir.isDirectory() || dir.getUsableSpace()<HEADROOM+PAGE)
            throw new IOException("storage reserve");
    }
    static void writeLock()throws IOException{
        try{WRITER.acquire();}catch(InterruptedException e){Thread.currentThread().interrupt();throw new InterruptedIOException();}
    }
    synchronized long size(){return amount;}
    synchronized void append(byte[] b,int n)throws IOException {
        if(closed||n<=0||n>PAGE)throw new IOException("closed");
        writeLock();
        try{
            if(output==null||writePos+n>PAGE){
                space(root);
                if(output!=null)output.close();
                File f=File.createTempFile("ts-",".buf",root);
                try{output=new RandomAccessFile(f,"rw");}catch(IOException e){f.delete();throw e;}
                pages.addLast(f);writePos=0;
            }
            output.write(b,0,n);writePos+=n;amount+=n;
        }finally{WRITER.release();}
    }
    synchronized int read(byte[] b,int off,int len)throws IOException{
        if(closed)throw new IOException("closed");
        if(amount==0)return 0;
        File f=pages.getFirst();
        if(input==null)input=new RandomAccessFile(f,"r");
        int n=input.read(b,off,(int)Math.min(len,amount));
        if(n<=0)throw new EOFException("invalid cache");
        amount-=n;readPos+=n;
        if(readPos==f.length() || amount==0){
            input.close();input=null;readPos=0;
            if(pages.size()==1){output.close();output=null;writePos=0;}
            pages.removeFirst().delete();
        }
        return n;
    }
    static void dispose(Closeable c){if(c!=null)try{c.close();}catch(IOException ignored){}}
    synchronized void close(){
        closed=true;dispose(input);dispose(output);
        input=output=null;
        for(File f:pages)f.delete();
        pages.clear();amount=0;
    }
}
