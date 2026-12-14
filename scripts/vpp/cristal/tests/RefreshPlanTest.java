package com.hfrc.ottnavigator.uhdextreme.uhd.vpp;

import static com.hfrc.ottnavigator.uhdextreme.uhd.vpp.RefreshPlan.*;
import static com.hfrc.ottnavigator.uhdextreme.uhd.vpp.RefreshPlan.Policy.*;
import java.io.BufferedReader;
import java.io.InputStreamReader;

/** Xiaomi mode IDs from the lab display are fixtures, not defaults for another TV. */
public final class RefreshPlanTest {
    private static int assertions;
    private static Mode tv(int id, float hz) { return new Mode(id, 3840, 2160, hz, false); }
    private static final Mode[] TV = {tv(43,59.94006f),tv(44,60.000004f),tv(45,50),
        tv(46,29.97003f),tv(47,30.000002f),tv(48,25),tv(49,23.976025f),tv(50,24.000002f)};
    private static void check(boolean ok, String msg) {
        ++assertions;
        if (!ok) throw new AssertionError(msg);
    }
    private static Action begin(RefreshPlan plan, float fps, Mode current, Mode[] modes, boolean all) {
        check("WAIT".equals(plan.observe(0,fps,current,modes,1280,720,all).state),"one reading");
        return plan.observe(1000,fps,current,modes,1280,720,all);
    }
    private static void replay() throws Exception {
        BufferedReader reader = new BufferedReader(new InputStreamReader(System.in, "UTF-8"));
        RefreshPlan plan = new RefreshPlan(Options.exact());
        int keep = 0, abstained = 0;
        for (String line; (line=reader.readLine()) != null;) {
            String[] fields = line.split(",");
            float fps = Float.parseFloat(fields[1]);
            Mode active = tv(Integer.parseInt(fields[2]),Float.parseFloat(fields[3]));
            Action a = plan.observe(Long.parseLong(fields[0]),fps,active,TV,1280,720,true);
            if (a.state.equals("KEEP")) keep++;
            else if (a.state.equals("WAIT")) abstained++;
            else throw new AssertionError("unexpected change in Xiaomi replay: " + a.state);
        }
        check(keep == 4 && abstained == 22,"all 26 samples");
        System.out.println("Xiaomi F1 replay: 26 observations, 4 verified matches, 22 waits, zero requests");
    }
    public static void main(String[] args) throws Exception {
        if (args.length != 0 && args[0].equals("replay")) { replay(); return; }
        Options strict = Options.exact();
        Options multiples = new Options(MULTIPLE,true,0,0,null);
        for (Mode target : TV) {
            Mode active = target.id==44 ? TV[2] : TV[1];
            RefreshPlan plan = new RefreshPlan(strict);
            float source = target.hz;
            Action a = begin(plan,source,active,TV,true);
            check(a.state.equals("REQUEST") && a.target.id == target.id,"exact "+source);
            check(plan.confirm(2000,active).state.equals("PENDING"),"no premature success");
            check(plan.confirm(2100,tv(target.id,48)).state.equals("PENDING"),"wrong Hz");
            check(plan.confirm(2200,target).state.equals("CONFIRMED"),"physical display");
            check(plan.confirm(2300,target).state.equals("CONFIRMED"),"no repeated request");
            check(plan.stop().state.equals("RESTORE"),"return to original owner");
            check(!plan.stop().state.equals("RESTORE"),"idempotent");
        }
        check(Options.legacyEnabled(null) && Options.legacyEnabled("true")
                && !Options.legacyEnabled(" False "),"9.5.6 toggle storage");
        check(begin(new RefreshPlan(Options.defaults()),50,TV[1],TV,true).state.equals("WAIT"),"off");
        check(begin(new RefreshPlan(strict),25,TV[2],TV,true).target.id==48,"1:1 required");
        check(begin(new RefreshPlan(multiples),25,TV[2],TV,true).reason.equals("MULTIPLE"),"2x");
        check(begin(new RefreshPlan(multiples),29.97f,TV[0],TV,true).reason.equals("MULTIPLE"),"NTSC 2x");
        check(begin(new RefreshPlan(multiples),24,tv(77,120),TV,true).reason.equals("MULTIPLE"),"5x");
        check(begin(new RefreshPlan(multiples),59.94f,TV[1],TV,true).reason.equals("APPROXIMATE"),"twins opt in");
        check(begin(new RefreshPlan(strict),59.94f,TV[1],TV,true).target.id==43,"twins opt out");
        check(begin(new RefreshPlan(multiples),24,TV[1],new Mode[]{TV[1]},true).state.equals("WAIT"),"reject 3:2");
        Options denied = new Options(EXACT,false,0,0,null,tv(999,50));
        check(begin(new RefreshPlan(denied),50,TV[1],TV,true).state.equals("WAIT"),"exclude after reconnect");
        check(begin(new RefreshPlan(strict),50,TV[1],TV,false).state.equals("WAIT"),"no blackouts");
        Mode smooth = new Mode(72,3840,2160,50,true);
        check(begin(new RefreshPlan(strict),50,TV[1],new Mode[]{smooth},false).target.id==72,"seamless");
        Mode hd = new Mode(62,1920,1080,50,false), sd = new Mode(63,720,576,50,false);
        check(begin(new RefreshPlan(strict),50,TV[1],new Mode[]{hd},true).state.equals("WAIT"),"keep UHD");
        Options scale = new Options(SCALE,false,0,0,null);
        check(begin(new RefreshPlan(scale),50,TV[1],new Mode[]{sd,hd},true).target.id==62,"never below source");
        Options lock = new Options(EXACT,false,1920,1080,null);
        check(begin(new RefreshPlan(lock),50,TV[1],new Mode[]{TV[2],hd},true).target.id==62,"pinned resolution");
        RefreshPlan fixed = new RefreshPlan(new Options(FIXED,false,0,0,tv(100,24)));
        Action f = fixed.tick(0,true,0,1280,720,TV[1],TV,true,true);
        check(f.state.equals("REQUEST") && f.fps==0 && f.target.id==50,"explicit fixed mode");
        RefreshPlan blocked = new RefreshPlan(new Options(FIXED,false,0,0,tv(100,24)));
        check(blocked.tick(0,true,0,1280,720,TV[1],TV,false,true).reason.equals("SYSTEM_POLICY"),"system never");
        RefreshPlan deniedByTv = new RefreshPlan(strict);
        begin(deniedByTv,50,TV[1],TV,true);
        check(deniedByTv.confirm(6000,TV[1]).state.equals("RESTORE"),"timeout");
        check(deniedByTv.observe(7000,50,TV[1],TV,1280,720,true).state.equals("WAIT"),"no retry loop");
        RefreshPlan gap = new RefreshPlan(strict);
        gap.observe(0,50,TV[1],TV,1280,720,true);
        check(gap.observe(3000,50,TV[1],TV,1280,720,true).state.equals("WAIT"),"stale");
        for (int i=0;i<4;++i) {
            RefreshPlan timed = new RefreshPlan(strict);
            Action a = null;
            for (int t=0;t<5;t++) {
                for (int j=0;j<50;j++) {
                    if (i==2 && j%2==1) continue;
                    if (i!=3 || t==0) timed.frame(1000000L*t+20000*j,i==1 ? 25 : i==3 ? 50 : -1);
                }
                a=timed.tick(t*1000,true,i==2 ? 25 : 0,1280,720,TV[1],TV,true,true);
                if (i!=0) check(a.target==null,"reject half-rate, stale format and false metadata");
            }
            if (i==0) check(a.target!=null && a.target.id==45,"PTS recovery");
        }
        check(RefreshMenu.entries(strict,TV,28,true,true).length==0,"simplified");
        check(RefreshMenu.entries(strict,TV,28,false,false).length==4,"automatic policies");
        check(RefreshMenu.entries(strict,new Mode[]{TV[1]},28,false,true).length==1,"fixed TV");
        check(RefreshMenu.entries(strict,TV,29,false,false).length==9,"fixed list");
        RefreshMenu.Entry[] more = RefreshMenu.entries(strict,TV,30,false,false);
        RefreshMenu.Entry[] expert = RefreshMenu.entries(strict,TV,30,false,true);
        check(expert.length == more.length + TV.length, "expert exclusions");
        check(more[more.length-1].options==null,"information only");
        check(RefreshMenu.entries(strict,TV,27,false,true).length==0,"unrelated row");
        Options excludeFirst = expert[3].options;
        check(excludeFirst.exclusions().length==1,"exclude");
        check(RefreshMenu.entries(excludeFirst,TV,30,false,true)[3].options.exclusions().length==0,"undo");
        System.out.println("RefreshPlan passed " + assertions + " checks");
    }
}
