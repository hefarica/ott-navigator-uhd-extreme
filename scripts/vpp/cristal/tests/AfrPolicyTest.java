package com.hfrc.ottnavigator.uhdextreme.uhd.vpp;

public final class AfrPolicyTest {
    static void check(boolean ok) { if (!ok) throw new AssertionError(); }
    static void feed(AfrPolicy p, double hz, float format, int skip) {
        for (int i = 0; i <= Math.round(hz * 3.5); ++i) {
            if (skip == 0 || i % skip != skip - 1) p.frame(Math.round(i * 1e6 / hz), format);
        }
    }
    public static void main(String[] args) {
        AfrPolicy p = new AfrPolicy();
        for (double hz : new double[]{24000d/1001,24,25,30000d/1001,30,48000d/1001,48,50,60000d/1001,60}) {
            p.reset();
            feed(p,hz,-1,0);
            check(Math.abs(p.resolve(true,0)-hz)<0.00001 && p.origin().equals("PTS"));
            check(p.resolve(true,0)==0);
        }
        check(AfrPolicy.match(25,50).equals("EXACT"));
        check(AfrPolicy.match(50,50).equals("EXACT"));
        check(AfrPolicy.match(25,60).equals("MISMATCH"));
        check(AfrPolicy.match(50,59.94f).equals("MISMATCH"));
        check(AfrPolicy.match(24,60).equals("MISMATCH"));
        check(AfrPolicy.match(23.976f,24).equals("TWIN"));
        check(AfrPolicy.match(29.97f,60).equals("TWIN"));
        check(AfrPolicy.match(60,59.94f).equals("TWIN"));
        check(AfrPolicy.match(23.976f,120).equals("TWIN"));
        check(AfrPolicy.match(0,60).equals("UNKNOWN"));
        check(AfrPolicy.match(24,Float.NaN).equals("UNKNOWN"));
        feed(p,50,Float.NaN,9);
        check(p.resolve(true,18)==50 && p.origin().equals("PTS"));
        p.reset();
        feed(p,50,-1,2);
        check(p.resolve(true,85)==0);
        p.reset();
        feed(p,25,50,0);
        check(p.resolve(true,85)==50 && p.origin().equals("FORMAT"));
        p.reset();
        feed(p,60,-1,3);
        check(p.resolve(true,40)==0);
        p.reset();
        p.frame(0,59.94f);
        check(p.resolve(false,0)==0);
        p.frame(1000000,Float.POSITIVE_INFINITY);
        check(p.resolve(true,0)==0);
        p.reset();
        feed(p,50,-1,0);
        p.frame(1200,-1);
        check(p.resolve(true,0)==0);
        System.out.println("AFR clock, fractional modes, gaps, reset and pause passed");
    }
}
