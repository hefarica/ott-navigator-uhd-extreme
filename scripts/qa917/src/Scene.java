package cristal.krystal;
import java.nio.ByteBuffer;
import java.util.Arrays;

/** Analysis is confined to a 32 x 18 downsample. No frames or identifiers are logged. */
final class Scene {
    static final int W=32,H=18,N=W*H;
    private int[] last=new int[N],cur=new int[N],hist=new int[16],prev=new int[16];
    int flags,age,seq;
    boolean cut,known;
    double movement,grain,edges,chroma,stationary;
    void clear(){known=cut=false;flags=age=seq=0;Arrays.fill(hist,0);Arrays.fill(prev,0);}
    void accept(ByteBuffer in,boolean low){
        if(in.remaining()<4*N)throw new IllegalArgumentException("frame");
        Arrays.fill(hist,0);
        int diff=0,sat=0,green=0,edge=0,text=0,k=0,shadow=0;
        double noise=0,total=0;
        for(int i=0;i<N;i++){
            int r=in.get()&255,g=in.get()&255,b=in.get()&255;in.get();
            int y=cur[i]=(54*r+183*g+19*b+128)>>8;
            hist[y>>4]++;
            if(y<75)shadow++;
            if(g>r+13&&g>b+13)green++;
            sat+=Math.max(r,Math.max(g,b))-Math.min(r,Math.min(g,b));
            if(known)diff+=Math.abs(y-last[i]);
        }
        for(int j=1;j<H-1;j++)for(int i=1;i<W-1;i++){
            int ix=j*W+i, y=cur[ix],dx=Math.abs(cur[ix-1]-cur[ix+1]),dy=Math.abs(cur[ix-W]-cur[ix+W]);
            if(dx+dy>42){edge++;if(known&&Math.abs(y-last[ix])<=3)text++;}
            if(dx+dy<20){
                double v=y-(cur[ix-1]+cur[ix+1]+cur[ix-W]+cur[ix+W])*.25;
                k++;total+=v;noise+=v*v;
            }
        }
        int change=0;for(int i=0;i<16;i++)change+=Math.abs(hist[i]-prev[i]);
        movement=(double)diff/N;grain=k>=8?Math.max(0,noise/k-(total/k)*(total/k)):0;
        edges=edge/480.;chroma=(double)sat/N;stationary=text/480.;
        cut=known&&(change>N*.72||movement>54.);
        flags=(grain>4?1:0)|(shadow>N/5?2:0)|(edges>.10?4:0)|(movement>12?8:0)|
              (green>N*.26&&chroma>16?16:0)|(stationary>.025?32:0)|(low?64:0);
        int[] swap=prev;prev=hist;hist=swap;
        swap=last;last=cur;cur=swap;known=true;seq++;age=0;
    }
    String currentHistogram(){return Arrays.toString(prev);}
}
