package cristal.voraz;

/** Deterministic closed-loop budget tests. Uses compressed bytes and virtual monotonic time. */
public final class VisualTest {
    private static int checks;
    static void check(boolean ok,String message){
        checks++;
        if(!ok)throw new AssertionError(message);
    }
    static boolean same(double a,double b){return Math.abs(a-b)<1e-7;}
    static Control measured(){
        Control c=new Control(2,4);
        c.configure(12,24,5);
        c.tune(6,.25,6,0);
        for(int i=0;i<=2;i++)c.sample(1000*i,1000000*i,1000000*i,1000*i,12,0,true,2,22,0,true);
        check("media".equals(c.source)&&same(c.rate,8),"measured content before nominal");
        check(c.full,"target reached");
        return c;
    }
    static int paint(Control c,long time,int mode,long work,long texture,long reserve){
        return c.visual(time,mode,50,work,texture,reserve,22000000L,50f);
    }
    static Control draining(int mode,long memory){
        Control c=measured();
        check(paint(c,2000,mode,100000000L,memory,12000)==0,"first window");
        c.sample(3000,2100000,2100000,3000,11.1,0,true,1,22,0,true);
        check(c.full&&!c.burst(3000),"base hysteresis");
        int lead=paint(c,3000,mode,200000000L,memory,11100);
        check(lead==180,"loss 900ms x submit share 0.2");
        check(same(c.visualExtra,.24)&&same(c.desired(),10.24),"8 Mbps x .18 s / 6 s");
        check(!c.full&&c.burst(3000),"advance refill inside original cap");
        check(c.target()==12&&c.max()==24&&same(c.reserve,11.1),"unchanged goal");
        check(c.parallel(3000,true)==1&&c.parallel(3000,false)<=4,"limits");
        check(!c.ready(3000)&&!c.take(3000)&&!c.taken,"no retry");
        return c;
    }
    public static void main(String[] args) {
        for(int mode=0;mode<=6;mode++){
            Control c=draining(mode,8388608);
            check(c.visual(3200,mode,0,10000000,8388608,11000,22000000,50)==0,"no output");
            check(c.visualExtra==0&&c.desired()==c.baseRequired(),"base restored");
        }
        Control c=draining(2,0),big=draining(2,Long.MAX_VALUE);
        check(c.desired()==big.desired(),"texture bytes cannot buy network");
        c.expireVisual(4751);
        check(c.visualExtra==0&&c.visualLead==0,"stale");
        big.block(3100,"HTTP_429",true);
        check(big.visualExtra==0&&paint(big,3500,2,200000000,1,10500)==0,"HTTP hold");
        check(big.denied&&!big.burst(3500)&&big.parallel(3500,false)==1,"HTTP guard");
        c=draining(0,8192);c.pause(true);
        check(c.visualExtra==0&&c.visualAt<0&&!c.burst(3000),"pause clears");
        c=draining(5,8192);c.retarget(6);
        check(c.visualExtra==0&&c.visualAt<0,"profile clears");
        c=draining(3,8192);c.diskLimit("HOLD");
        check(c.visualExtra==0&&!c.burst(3100),"cache unavailable");
        c=draining(4,8192);c.updateReserve(11.1,.9);
        check(c.full&&c.visualExtra==0&&same(c.reserve,11.1),"inventory cap");
        c=draining(6,8192);
        c.sample(4000,3100000,3100000,4000,11.1,0,true,1,22,0,true);
        check(paint(c,4000,6,500000000,8192,11100)==0&&c.visualExtra==0,"stable");
        c.sample(5000,3100000,3100000,5000,10.1,0,false,0,22,0,false);
        check(paint(c,5000,6,500000000,8192,10100)==0&&c.visualExtra==0,"idle");
        c=draining(1,128);
        c.sample(4000,2100000,2100000,4000,10.1,0,true,1,22,0,true);
        check(paint(c,4000,1,1000000000,128,10100)==750,"hysteresis bound");
        c.sample(5000,3100000,2100000,5000,9.1,1,true,1,22,0,true);
        c.sample(6000,4100000,2100000,6000,8.1,2,true,1,22,0,true);
        check(c.flow==3&&paint(c,6000,1,100000000,128,8100)==0,"queue jam");
        System.out.println("PASS visual feedback, "+checks+" checks. 8 Mbps, loss 900ms, submit 20%, lead 180ms, requested margin 0.24 Mbps.");
    }
}
