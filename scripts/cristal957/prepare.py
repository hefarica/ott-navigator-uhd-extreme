"""Private inputs. Never install, copy a provider account or change a signed APK."""
import argparse, hashlib, io, os, subprocess, sys, zipfile
from pathlib import Path

PIN = "9def01f85379b3e187449aabdc46f3b4a32edea2"
BOOK = "442caea04eb9461e368f1db78a4321655944af64e671a9b30084cde2f89881d9"
HERE = Path(__file__).resolve().parent
def once(source, old, new):
    if source.count(old) != 1:
        raise ValueError("unexpected source " + old[:24])
    return source.replace(old,new)

def adapt(live):
    # Incorporate both stages without changing either historical trial.
    def update(name, changes):
        p = live / name
        s = p.read_text(encoding="utf8")
        for a,b in changes:
            s = once(s,a,b)
        p.write_text(s,encoding="utf8")
    update("candidate.py", [
        ('public native androidx.media3.exoplayer.ExoPlayer getExoPlayer();','''public native androidx.media3.exoplayer.ExoPlayer getExoPlayer();
        public static native void access$updateLab(PlaybackController c,int h);
        public static native int access$getSourceHeight$p(PlaybackController c);'''),
        ('return sorted(root.glob("*.java"))', '''declare(ROOT,"TomaRuntime","""public class TomaRuntime {
        public static native boolean direct();
        public static native long revision();
        public static native void reset();
        public static native void frame(long ns);
        public static native void tick(androidx.media3.exoplayer.ExoPlayer p,long generation,boolean ts,long buffer,int drops,boolean direct,float hint,double observed);
    }""")
    return sorted(root.glob("*.java"))'''),
        ('"media3-exoplayer","media3-ui"', '"media3-exoplayer","media3-ui","media3-datasource","media3-exoplayer-dash"'),
        ('name,"1.8.1","aar"','name,"1.11.1","aar"'),
        ('if stage=="F4":\n        sources','if stage in ("F4","F6"):\n        sources'),
        ('if stage=="F4":\n            allowed','if stage in ("F4","F6"):\n            allowed')])
    update("Patch.java", [
        ('if(nativeTrial) { methods.put', 'if(refresh) methods.put(C+"syncSourceFromFormat",7);\n        if(nativeTrial) { methods.put'),
        ('if(refresh) add(b,0,call(AFR,"close",List.of(C),"V",12));','''if(refresh) {
                    add(b,at(b,0xa8,IF_EQZ),call(AFR,"direct",List.of("Z"),"Z",4),new BuilderInstruction11x(MOVE_RESULT,4));
                    add(b,at(b,0xa4,IF_EQZ),call(AFR,"direct",List.of("Z"),"Z",4),new BuilderInstruction11x(MOVE_RESULT,4));
                    add(b,0,call(AFR,"close",List.of(C),"V",12),call(AFR,"begin",List.of(),"V"));
                }'''),
        ('case "syncSourceFromFormat" -> b.replaceInstruction(at(b,0x40,MOVE_RESULT),new BuilderInstruction11n(CONST_4,1,1));',
            '''case "syncSourceFromFormat" -> {
                if(refresh) add(b,at(b,0x40,MOVE_RESULT)+1,call(AFR,"direct",List.of("Z"),"Z",1),new BuilderInstruction11x(MOVE_RESULT,1));
                else b.replaceInstruction(at(b,0x40,MOVE_RESULT),new BuilderInstruction11n(CONST_4,1,1));
            }'''),
        ('"XtreamClient;livePlaybackUrl",10);\n            return;', '"XtreamClient;livePlaybackUrl",10);'),
        ('methods.put(C+"bindPlayer",8);', 'methods.put(C+"bindPlayer",8);\n            methods.put(C+"buildMediaSource",15);'),
        ('case "bindPlayer" ->', '''case "buildMediaSource" -> {
                String ds="Landroidx/media3/datasource/DataSource$Factory;";
                String ms="Landroidx/media3/exoplayer/source/MediaSource;";
                Label standard=b.newLabelForIndex(0);
                add(b,0,new BuilderInstruction22c(IGET_OBJECT,0,12,new ImmutableFieldReference(C,"dataSourceFactory",ds)),
                    call(AFR,"dash",List.of(S,ds),ms,13,0),new BuilderInstruction11x(MOVE_RESULT_OBJECT,0),
                    new BuilderInstruction21t(IF_EQZ,0,standard),new BuilderInstruction11x(RETURN_OBJECT,0));
            }
            case "bindPlayer" ->'''),
        ('call(AFR,"configure",List.of("Landroidx/media3/exoplayer/ExoPlayer;"),"V",0)',
         'call(AFR,"configure",List.of(C,"Landroidx/media3/exoplayer/ExoPlayer;"),"V",7,0)')])
    update("RefreshHost.java", [
        ("    private int drops,starts;", "    private int drops,starts;\n    private static long appliedRevision=-1;"),
        ("        if(!replaces(c)", """        if(replaces(c) && !access$getReleased$p(c) && access$getActive$p(c) && appliedRevision!=TomaRuntime.revision()){
            long revision=TomaRuntime.revision();
            TomaRuntime.reset();
            access$updateLab(c,access$getSourceHeight$p(c));
            appliedRevision=revision;
        }
        if(!replaces(c)"""),
        ("    private static volatile RefreshHost current;",'''    private static volatile RefreshHost current;
    public static boolean direct(boolean original){return original || TomaRuntime.direct();}
    public static void begin(){TomaRuntime.reset();}'''),
        ("h.window.frame(ptsUs,SystemClock.elapsedRealtime());","h.window.frame(ptsUs,SystemClock.elapsedRealtime());\n        TomaRuntime.frame(releaseNs);"),
        ("PlayerView view=LiveBridge.host(c);",'''TomaRuntime.tick(p,h.generation,access$getCurrentFormat$p(c)==com.hfrc.ottnavigator.uhdextreme.player.StreamFormat.MPEG_TS,
            access$bufferMs(c),delta,direct,h.hint,observed);
        PlayerView view=LiveBridge.host(c);'''),
        ('''public static void configure(ExoPlayer player) {
        player.setVideoChangeFrameRateStrategy(C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_ONLY_IF_SEAMLESS);
    }''','''public static void configure(PlaybackController c, ExoPlayer player) {
        Object setting=access$getContext$p(c).getSharedPreferences("uhd_settings",0).getAll().get("auto_frame_rate");
        int mode="false".equalsIgnoreCase(String.valueOf(setting)) ? C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF :
            C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_ONLY_IF_SEAMLESS;
        if (player.getVideoChangeFrameRateStrategy()!=mode) player.setVideoChangeFrameRateStrategy(mode);
    }
    public static androidx.media3.exoplayer.source.MediaSource dash(
        String url,androidx.media3.datasource.DataSource.Factory data) {
        String path=android.net.Uri.parse(url).getLastPathSegment();
        if (path==null || !path.toLowerCase(java.util.Locale.ROOT).endsWith(".mpd")) return null;
        return new androidx.media3.exoplayer.dash.DashMediaSource.Factory(data)
            .createMediaSource(androidx.media3.common.MediaItem.fromUri(url));
    }'''),
        ('        if(!p.isPlaying()', '        configure(c,p);\n        if(!p.isPlaying()')])

def prepare(args):
    out = args.out.resolve()
    out.mkdir(exist_ok=False)
    src = "scripts/vpp/cristal"
    old = subprocess.check_output(["git","archive","--format=zip",PIN,src],cwd=HERE.parents[1])
    with zipfile.ZipFile(io.BytesIO(old)) as z:
        z.extractall(out)
    root = out/src
    live = root/"continuity"
    adapt(live)
    sys.path[:0] = [str(live),str(root)]
    import candidate, ledger, control, profiles, verify, json
    verify.check(hashlib.sha256(args.workbook.read_bytes()).hexdigest()==BOOK,"unexpected validation workbook")
    control.require_stage(args.workbook,args.previous,args.backup,"Preparar")
    sheets = control.read_workbook(args.workbook,ledger.SHEETS)
    patches,record = profiles.project(args.previous)
    ledger.validate_plan(sheets,record["profiles"],args.previous.stat().st_size,candidate.CERT)
    sdk = Path(os.environ["ANDROID_HOME"])
    tool = sdk/"build-tools/36.0.0"/("apksigner.bat" if os.name=="nt" else "apksigner")
    verify.check(control.signer(tool,args.previous)==candidate.CERT,"unexpected 956 certificate")
    work = out/"player"
    apk = candidate.build(args.previous,work,sdk,"F6",patches)
    summary = candidate.inspect(args.previous,apk,patches,"F6")
    print(summary)
    (out/"inputs.json").write_text(json.dumps(dict(**summary,**record,workbook=BOOK,prior=verify.BASE_SHA256)),encoding="utf8")

if __name__=="__main__":
    ap=argparse.ArgumentParser()
    for key in ("previous","backup","workbook","out"):
        ap.add_argument("--"+key,type=Path,required=True)
    prepare(ap.parse_args())
