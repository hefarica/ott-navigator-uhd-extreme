"""Only four classes in the fingerprinted 90512. No change to the transport or timer."""
from pathlib import Path
import re, difflib
PK='com/hfrc/ottnavigator/uhdextreme/'
X='Lcristal/krystal/'
LAB=X+'Lab;'
R=X+'Render;'
S='L'+PK+'module/shaders/'
P=S+'EasuProgram;'
B=S+'LiveFrameBudget;'
Z='Landroidx/media3/common/util/Size;'
G='Landroidx/media3/common/util/GlProgram;'
GEOM='L'+PK+'uhd/geometry/UhdGeometryPlan;'
def hook(orig,out):
    changes=[]
    def save(cls,edits):
        filename=PK+cls+'.smali'
        base=(orig/filename).read_text()
        new=base
        for before,after in edits:
            if new.count(before)!=1: raise RuntimeError((cls,before[:85],new.count(before)))
            new=new.replace(before,after)
        target=out/filename;target.parent.mkdir(parents=True,exist_ok=True);target.write_text(new)
        changes.extend(difflib.unified_diff(base.splitlines(True),new.splitlines(True),'90512/'+filename,'90521/'+filename,n=1))
    x='.line 157\n    :cond_20b'
    save('ui/LabActivity',[(x,x+'''
    invoke-direct {v0}, L'''+PK+'''ui/LabActivity;->row()Landroid/widget/LinearLayout;
    move-result-object v1
    invoke-static {v1}, '''+LAB+'''->menu(Landroid/widget/LinearLayout;)V''')])
    def start(signature,reg,call):
        v=signature+'\n    .registers '+str(reg)
        return v,v+'\n    '+call
    marker='    :goto_15e\n    invoke-virtual {v3, v4}, '+S+'ContourPass$Companion;->setCurrent('+S+'ContourPass;)V'
    save('playback/ContourLab',[
        start(' load(Landroid/content/Context;)V',22,'invoke-static/range {p1 .. p1}, '+LAB+'->init(Landroid/content/Context;)V'),
        start(' reset()V',6,'invoke-static {}, '+LAB+'->reset()V'),
        start(' report(Lorg/json/JSONObject;)V',10,'invoke-static {p1}, '+LAB+'->report(Lorg/json/JSONObject;)V'),
        (marker,marker+'\n    invoke-static/range {p1 .. p2}, '+LAB+'->sample(Landroidx/media3/exoplayer/ExoPlayer;Ljava/lang/String;)V')])
    # Existing adaptive live SDR path only. Keep the original plan for bars, bypass, Normal and fallback.
    key='    :goto_157\n    iget-object v12, p0, L'+PK+'playback/PlaybackShaderController;->liveBudget:'+B
    before='    .line 291\n    invoke-static {v8}, Lkotlin/collections/CollectionsKt;->build(Ljava/util/List;)Ljava/util/List;'
    save('playback/PlaybackShaderController',[(key,key+f'''
    invoke-static {{v0}}, {LAB}->single({GEOM})Z
    move-result v7
    if-eqz v7, :qa917_original_plan
    invoke-virtual {{v0}}, {GEOM}->getCanvasWidth()I
    move-result v10
    invoke-virtual {{v0}}, {GEOM}->getCanvasHeight()I
    move-result v11
    invoke-virtual {{v9, v10, v11, v12}}, {S}UhdRealtime;->edge(II{B})Landroidx/media3/common/Effect;
    move-result-object v9
    invoke-interface {{v8, v9}}, Ljava/util/List;->add(Ljava/lang/Object;)Z
    goto/16 :qa917_done
    :qa917_original_plan
    const/4 v7, 0x1'''),(before,'    :qa917_done\n'+before)])
    v='.field private lastPts:J'
    cfg='    .line 150\n    iget-object v0, p0, '+P+'->program:'+G
    call='    invoke-static {v0, v7, v1}, Landroid/opengl/GLES20;->glDrawArrays(III)V'
    end='    :try_start_0\n    iget-object v0, p0, '+P+'->motion:'+S+'MotionMap;'
    save('module/shaders/EasuProgram',[(v,v+'\n.field private qa917:'+R),
        (cfg,f'''    iget-object v0, p0, {P}->qa917:{R}
    invoke-static {{v0}}, {R}->close({R})V
    iget-object v0, p0, {P}->target:{Z}
    iget-object v1, p0, {P}->budget:{B}
    iget-object v2, p0, {P}->program:{G}
    invoke-static {{v0, v1, v2, p1, p2}}, {R}->create({Z}{B}{G}II){R}
    move-result-object v0
    iput-object v0, p0, {P}->qa917:{R}
'''+cfg),
        (call,f'''    iget-object v2, p0, {P}->qa917:{R}
    invoke-static {{v2, p1, v8, v9}}, {R}->submit({R}I{S}ContourPass;Z)Z
    move-result v2
    if-nez v2, :qa917_drawn
'''+call+'\n    :qa917_drawn'),
        (end,f'''    iget-object v0, p0, {P}->qa917:{R}
    invoke-static {{v0}}, {R}->close({R})V
'''+end)])
    (out.parent/'hooks.diff').write_text(''.join(changes))
