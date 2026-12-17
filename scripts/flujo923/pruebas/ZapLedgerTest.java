package com.hfrc.ottnavigator.lab;

public final class ZapLedgerTest {
    static int checks;
    static void check(boolean ok, String what) {
        checks++;
        if (!ok) throw new AssertionError(what);
    }
    public static void main(String[] args) {
        ZapLedger z = new ZapLedger();
        check("CLOSED".equals(z.phase()),"initial");
        check(!z.bind(0,5),"unrequested bind");
        z.request(1,10,false);
        String a = z.id;
        check("QUEUED".equals(z.phase()),"queued");
        check(!z.frame(a,a,11,12),"unbound cannot render");
        check(!z.bind(1,9),"out-of-order bind");
        check(z.bind(1,20),"first bind");
        check(!z.bind(1,21),"double bind");
        check(!z.fault(a,19,true),"old error");
        check(!z.fault(a,22,false),"unrelated error");
        check(z.fault(a,22,true),"current error");
        check(!z.frame(a,a,19,22),"old timestamp");
        check(!z.frame(a,a,22,21),"future timestamp");
        check(!z.frame(null,a,23,24),"missing timeline");
        check(z.frame(a,a,23,24),"A committed");
        check(!z.frame(a,a,24,25),"single commit");
        check(z.firstMs()==13,"end-to-end first frame");
        z.request(2,25,false);
        String b = z.id;
        check(!z.fault(a,26,true),"old error after selection");
        check(!z.frame(a,a,26,27),"old callback before bind");
        check(z.bind(2,30),"B bound");
        z.request(3,31,false);
        String a2 = z.id;
        check(z.superseded==1 && z.commits==1,"B superseded");
        check(!a.equals(a2),"A to B to A requires unique attempt");
        check(!z.bind(2,32),"late bind");
        check(z.bind(3,33),"new A");
        check(!z.frame(b,a2,34,35),"B stale");
        check(!z.frame(a,a2,34,35),"original A stale");
        check(!z.frame(a2,b,34,35),"wrong active item");
        check(!z.fault(b,35,true),"wrong-source error");
        check(z.frame(a2,a2,36,37),"new A committed");
        check(z.firstMs()==5 && z.commits==2,"new A end-to-end");
        z.request(4,40,false);
        String c = z.id;
        check(z.bind(4,42),"C");
        z.request(5,60,true);
        String c2 = z.id;
        check(!z.owns(c),"retire before retry");
        check(z.bind(5,61),"C retry");
        check(!z.frame(c,c2,62,63),"late C");
        check(z.frame(c2,c2,63,64),"C retry frame");
        check(z.firstMs()==23 && z.reopenings==1,"retry retains original request time");
        long last = z.serial();
        z.close();
        check(!z.frame(c2,c2,64,65),"late frame after stop");
        check(z.serial()!=last,"stop retires TS reader");
        z.request(1,70,false);
        check(!z.id.equals(a),"generation reuse in new service");
        check(z.bind(1,71),"new service");
        check(z.frame(z.id,z.id,73,75),"new service frame");
        z.request(2,80,true);
        check(z.bind(2,90) && z.frame(z.id,z.id,105,106) && z.firstMs()==25,
            "recovery measured separately from first tune");
        int standalone = checks;
        for(int n=1;n<=100;n++) {
            ZapLedger run=new ZapLedger();
            String[] ids=new String[n];
            for(int i=0;i<n;i++) {
                run.request(7+i,100+2*i,false);
                ids[i]=run.id;
                if ((i&1)==0 && i+1<n) check(run.bind(7+i,101+2*i),"interleaving");
            }
            check(run.bind(6+n,305),"bind winner");
            for(int i=0;i<n-1;i++) check(!run.frame(ids[i],run.id,308,309),"reject late frames");
            check(run.frame(run.id,run.id,311,312),"last wins");
            check(run.commits==1 && run.superseded==n-1 && "FIRST_FRAME".equals(run.phase()),"one commit");
        }
        System.out.println("ZAP OK scenarios=" + standalone + " bursts=100 totalAssertions=" + checks);
    }
}
