package cristal.krystal;
// Immutable assets from 90521, verified separately by the packaging step.
final class Pins {
    static final String VISUAL="6532c50fccdaa915277723264b959b13f48bd8681a761939947bfe270a6202ac";
    static final String SCRIPT="808a708263e31e79cb7e97b39eaec8d35e4c5852defdbe7bdea0654b9e0428a4";
    static final String VM="32b4f247d191f96325f7dab750fc61e4ba4610b131152f4a267181e631b08966";
    static final String VERTEX="db4cadaddfa20308bdb96d77c074339d4ab018cafc0fe68b69abc3305a813e53";
    static final String FRAGMENT="81884ce51e9493b55d3c29d81d100061b13571ebbca9531ce4cd929c669613be";
    static final String POLICY="9915bc94f78f08a9c27328c5e8ad80d6390cb73814a84a84904245aadb155f11";
    static double bpp(String name) {
        if ("P0".equals(name)) return 0.07;
        if ("P0.5".equals(name)) return 0.06;
        if ("P1".equals(name)) return 0.075;
        if ("P1.5".equals(name)) return 0.075;
        if ("P2".equals(name)) return 0.07;
        if ("P2.5".equals(name)) return 0.06;
        if ("P3".equals(name)) return 0.06;
        if ("P3.5".equals(name)) return 0.06;
        if ("P4".equals(name)) return 0.075;
        if ("P4.5".equals(name)) return 0.075;
        if ("P5".equals(name)) return 0.075;
        if ("P5.5".equals(name)) return 0.075;
        return 0.;
    }
    static final boolean AUTO=true;
}
