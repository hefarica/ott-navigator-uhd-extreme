package cristal.krystal;
import java.nio.Buffer;
import java.nio.ByteBuffer;
import static android.opengl.GLES30.*;

/** One asynchronous 32 x 18 sample per 6 submitted frames. Never wait for a fence.
 * Use linear float samples for HDR. No readback of full-size frames. All state is restored. */
final class Meter {
    private final int[] fbo=new int[1],tex=new int[1],pack=new int[1],reg=new int[1];
    private long fence;
    private final boolean hdr;
    private final int SIZE;
    private final ByteBuffer preview;
    Meter(){this(false);}
    Meter(boolean hdr){
        this.hdr=hdr;SIZE=Scene.N*(hdr?16:4);preview=hdr?ByteBuffer.allocate(Scene.N*4):null;
    }
    private ByteBuffer analysis(ByteBuffer in){
        if(!hdr)return in;
        // Map just the 32 x 18 analysis copy. Never quantize the display texture.
        in.order(java.nio.ByteOrder.nativeOrder());
        preview.clear();
        for(int i=0;i<Scene.N*4;i++){
            float a=Math.max(0f,in.getFloat());
            preview.put((byte)Math.round(255.0*Math.sqrt(a/(1.+a))));
        }
        preview.flip();
        return preview;
    }
    private int get(int name){glGetIntegerv(name,reg,0);return reg[0];}
    private void reject(){throw new IllegalStateException("meter");}
    int texture(){return tex[0];}
    private void allocate(){
        glGenTextures(1,tex,0);
        glBindTexture(GL_TEXTURE_2D,tex[0]);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
        glTexImage2D(GL_TEXTURE_2D,0,hdr?GL_RGBA16F:GL_RGBA8,Scene.W,Scene.H,0,GL_RGBA,hdr?GL_HALF_FLOAT:GL_UNSIGNED_BYTE,null);
        glGenFramebuffers(1,fbo,0);
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER,fbo[0]);
        glFramebufferTexture2D(GL_DRAW_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,tex[0],0);
        if(glCheckFramebufferStatus(GL_DRAW_FRAMEBUFFER)!=GL_FRAMEBUFFER_COMPLETE)reject();
        glGenBuffers(1,pack,0);
        glBindBuffer(GL_PIXEL_PACK_BUFFER,pack[0]);
        glBufferData(GL_PIXEL_PACK_BUFFER,SIZE,null,GL_STREAM_READ);
        if(glGetError()!=GL_NO_ERROR||pack[0]==0||tex[0]==0||fbo[0]==0)reject();
    }
    void collect(Scene state,boolean low){
        if(fence==0)return;
        int res=glClientWaitSync(fence,0,0);
        if(res==GL_TIMEOUT_EXPIRED)return;
        if(res==GL_WAIT_FAILED)reject();
        glDeleteSync(fence);fence=0;
        int orig=get(GL_PIXEL_PACK_BUFFER_BINDING);
        try{
            glBindBuffer(GL_PIXEL_PACK_BUFFER,pack[0]);
            Buffer buf=glMapBufferRange(GL_PIXEL_PACK_BUFFER,0,SIZE,GL_MAP_READ_BIT);
            if(buf==null)reject();
            try{state.accept(analysis((ByteBuffer)buf),low);}
            finally{if(!glUnmapBuffer(GL_PIXEL_PACK_BUFFER))reject();}
        }finally{glBindBuffer(GL_PIXEL_PACK_BUFFER,orig);}
    }
    void queue(int w,int h){
        if(fence!=0)return;
        int src=get(GL_READ_FRAMEBUFFER_BINDING),dst=get(GL_DRAW_FRAMEBUFFER_BINDING);
        int buf=get(GL_PIXEL_PACK_BUFFER_BINDING),tex0=get(GL_TEXTURE_BINDING_2D);
        if(get(GL_PACK_ROW_LENGTH)!=0||get(GL_PACK_SKIP_ROWS)!=0||get(GL_PACK_SKIP_PIXELS)!=0)reject();
        boolean scissor=glIsEnabled(GL_SCISSOR_TEST);
        try{
            if(scissor)glDisable(GL_SCISSOR_TEST);
            if(tex[0]==0)allocate();
            glBindFramebuffer(GL_READ_FRAMEBUFFER,dst);
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER,fbo[0]);
            glBlitFramebuffer(0,0,w,h,0,0,Scene.W,Scene.H,GL_COLOR_BUFFER_BIT,GL_LINEAR);
            glBindFramebuffer(GL_READ_FRAMEBUFFER,fbo[0]);
            glBindBuffer(GL_PIXEL_PACK_BUFFER,pack[0]);
            glReadPixels(0,0,Scene.W,Scene.H,GL_RGBA,hdr?GL_FLOAT:GL_UNSIGNED_BYTE,0);
            fence=glFenceSync(GL_SYNC_GPU_COMMANDS_COMPLETE,0);
            if(fence==0||glGetError()!=GL_NO_ERROR)reject();
        }finally{
            glBindBuffer(GL_PIXEL_PACK_BUFFER,buf);
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER,dst);
            glBindFramebuffer(GL_READ_FRAMEBUFFER,src);
            glBindTexture(GL_TEXTURE_2D,tex0);
            if(scissor)glEnable(GL_SCISSOR_TEST);
        }
    }
    void release(){
        if(fence!=0)glDeleteSync(fence);
        if(fbo[0]!=0)glDeleteFramebuffers(1,fbo,0);
        if(tex[0]!=0)glDeleteTextures(1,tex,0);
        if(pack[0]!=0)glDeleteBuffers(1,pack,0);
        fence=0;fbo[0]=tex[0]=pack[0]=0;
    }
}
