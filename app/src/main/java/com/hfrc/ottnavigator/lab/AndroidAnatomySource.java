package com.hfrc.ottnavigator.lab;

import android.app.ActivityManager;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.hardware.display.DisplayManager;
import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.os.Build;
import android.view.Display;
import java.io.File;
import java.io.FileInputStream;

/** Lectura local del propio paquete sin persistir identificadores del equipo ni rutas privadas. */
public final class AndroidAnatomySource implements AnatomySource {
    private final Context app;
    public AndroidAnatomySource(Context context) { app=context; }
    @SuppressWarnings("deprecation")
    private void identity(Anatomy a) throws Exception {
        boolean modern=Build.VERSION.SDK_INT>=28;
        int flags=modern ? PackageManager.GET_SIGNING_CERTIFICATES : PackageManager.GET_SIGNATURES;
        PackageInfo info=app.getPackageManager().getPackageInfo(app.getPackageName(),flags);
        a.packageName=info.packageName;
        a.versionCode=modern ? info.getLongVersionCode() : info.versionCode;
        a.versionName=info.versionName;
        if(info.applicationInfo==null) return;
        if(Build.VERSION.SDK_INT>=24) a.minSdk=info.applicationInfo.minSdkVersion;
        a.targetSdk=info.applicationInfo.targetSdkVersion;
        Signature[] signatures=modern
                ? (info.signingInfo==null ? null : info.signingInfo.getApkContentsSigners()) : info.signatures;
        if(signatures==null || signatures.length!=1) return;
        a.signerSha256=AnatomySelfScan.sha256Hex(signatures[0].toByteArray());
        File apk=new File(info.applicationInfo.sourceDir);
        a.apkSha256=AnatomySelfScan.hash(new FileInputStream(apk));
        if(info.applicationInfo.splitSourceDirs!=null && info.applicationInfo.splitSourceDirs.length>0) return;
        if(LabIdentity.CERT.equals(a.signerSha256) && LabIdentity.PACKAGE.equals(a.packageName)
                && a.versionCode==90524) a.payloadSha256=LabIdentity.payload(apk);
    }
    private boolean has(String className) {
        try {Class.forName(className,false,app.getClassLoader());return true;}
        catch(Exception | LinkageError e){return false;}
    }
    private void libraries(Anatomy a) {
        a.hlsSource=has("androidx.media3.exoplayer.hls.HlsMediaSource");
        a.dashSource=has("androidx.media3.exoplayer.dash.DashMediaSource")
                && has("androidx.media3.exoplayer.dash.manifest.DashManifestParser");
        a.fmp4Extractor=has("androidx.media3.extractor.mp4.FragmentedMp4Extractor");
        a.tsExtractor=has("androidx.media3.extractor.ts.TsExtractor");
        a.selectorPresent=has("cristal.entrega.KrystalDeliverySelector");
        a.chainMarksPresent=has("com.hfrc.ottnavigator.uhdextreme.playback.Flujo") && has("cristal.voraz.Wire");
        a.llParserPresent=a.hlsSource && has("androidx.media3.exoplayer.hls.playlist.HlsPlaylistParser")
                && has("cristal.entrega.DeliveryEvidence")
                && has("com.hfrc.ottnavigator.uhdextreme.module.ll.LiveConfigFactory");
    }
    private void codecs(Anatomy a) {
        for(MediaCodecInfo c:new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos()) {
            if(c==null || c.isEncoder()) continue;
            for(String type:c.getSupportedTypes()) {
                try {
                    MediaCodecInfo.CodecCapabilities caps=c.getCapabilitiesForType(type);
                    if(caps==null || caps.getVideoCapabilities()==null ||
                            caps.isFeatureRequired(MediaCodecInfo.CodecCapabilities.FEATURE_SecurePlayback)) continue;
                    if("video/avc".equalsIgnoreCase(type)) a.avcDecoder=true;
                    if("video/av01".equalsIgnoreCase(type)) a.av1Decoder=true;
                    if(!"video/hevc".equalsIgnoreCase(type) && !"video/x-hevc".equalsIgnoreCase(type)) continue;
                    a.hevcDecoder=true;
                    if(caps.profileLevels==null) continue;
                    for(MediaCodecInfo.CodecProfileLevel entry:caps.profileLevels) {
                        if(entry==null) continue;
                        int p=entry.profile;
                        if(p==MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10
                                || p==MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10HDR10
                                || p==MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10HDR10Plus) a.hevc10bit=true;
                    }
                } catch(RuntimeException | LinkageError unsupported) { /* Se prueba el siguiente tipo. */ }
            }
        }
    }
    @SuppressWarnings("deprecation")
    private void display(Anatomy a) {
        DisplayManager manager=(DisplayManager)app.getSystemService(Context.DISPLAY_SERVICE);
        Display d=manager==null ? null : manager.getDisplay(Display.DEFAULT_DISPLAY);
        if(d==null) return;
        a.displayHz=Float.toString(d.getRefreshRate());
        StringBuilder modes=new StringBuilder();
        for(Display.Mode mode:d.getSupportedModes()) {
            if(modes.length()>0) modes.append(',');
            modes.append(mode.getRefreshRate());
        }
        a.refreshModes=modes.toString();
        if(Build.VERSION.SDK_INT<24 || !a.hevc10bit) return;
        Display.HdrCapabilities hdr=d.getHdrCapabilities();
        if(hdr==null || hdr.getSupportedHdrTypes()==null) return;
        for(int type:hdr.getSupportedHdrTypes()) {
            if(type==Display.HdrCapabilities.HDR_TYPE_HDR10 || type==Display.HdrCapabilities.HDR_TYPE_HLG
                    || type==Display.HdrCapabilities.HDR_TYPE_HDR10_PLUS) a.hdrPassthrough=true;
        }
    }
    @Override public Anatomy read() {
        Anatomy a=new Anatomy();
        try {identity(a);} catch(Exception | LinkageError absent) {a.payloadSha256="";}
        try {codecs(a);} catch(RuntimeException | LinkageError ignored) {}
        try {display(a);} catch(RuntimeException | LinkageError ignored) {}
        try {
            ActivityManager am=(ActivityManager)app.getSystemService(Context.ACTIVITY_SERVICE);
            if(am!=null) {
                ActivityManager.MemoryInfo info=new ActivityManager.MemoryInfo();
                am.getMemoryInfo(info);
                a.memoryMb=(int)(info.totalMem/(1024*1024));
            }
        } catch(RuntimeException | LinkageError ignored) {}
        libraries(a);
        return a;
    }
}
