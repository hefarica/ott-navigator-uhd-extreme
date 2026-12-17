"""Exact release hooks only. Rebuild is refused on any class or instruction drift."""
from pathlib import Path
import re,difflib
from catalog import DNA,CONTOUR,check
ROOT='com/hfrc/ottnavigator/uhdextreme/'
P='L'+ROOT+'playback/'
N='L'+ROOT+'net/'
W='Lcristal/voraz/Wire;->'
D='Landroidx/media3/datasource/DataSource'
F=D+'$Factory;'
PLAYER='Landroidx/media3/exoplayer/ExoPlayer;'
def once(s,a,b):
    check(s.count(a)==1,('anchor',a,s.count(a)))
    return s.replace(a,b)
def after(s,anchor,t):return once(s,anchor,anchor+'\n    '+t)
def entry(s,method,t):
    m=re.findall(r'^\.method[^\n]* '+re.escape(method)+r'\([^\n]*\n    \.registers \d+',s,re.M)
    check(len(m)==1,method)
    return after(s,m[0],t)
def call(sig,regs='',how=''):
    return 'invoke-static'+how+' {'+regs+'}, '+W+sig
def hook(path,s,dna,overlay):
    name=Path(path).stem
    if name in ('TomaDna','ContourLab'):
        return s.replace(DNA,dna).replace(CONTOUR,overlay)
    if name=='UhdApplication':
        return after(s,'invoke-super {p0}, Landroid/app/Application;->onCreate()V',call('init(Landroid/content/Context;)V','p0'))
    if name=='BufferPolicy$Companion':
        # The time ceiling is distinct from the old in-memory byte ceiling.
        start=s.index('const-string v10, "exo_max_ms"')
        end=s.index('->coerceIn(III)I',start)
        part=s[start:end].replace('0x2bf20','0x57e40').replace('0xb4','0x168')
        return s[:start]+part+s[end:]
    if name=='LiveLoadControl':
        pattern='move-result v2\n\n    invoke-virtual/range {p1 .. p1}, '+P+'LoadControlPlan;->getBufferForPlaybackMs()I'
        cap='    :cond_e\n    iget-wide v0, p1, Landroidx/media3/exoplayer/LoadControl$Parameters;->bufferedDurationUs:J'
        s=after(s,cap,call('liveAtTarget(J)Z','v0, v1')+'\n    move-result v2\n    if-eqz v2, :live_continue\n    const/4 v2, 0x0\n    return v2\n    :live_continue')
        return once(s,pattern,'move-result v2\n    '+call('maxMs(I)I','v2')+'\n    '+pattern)
    if name=='PlaybackController':
        anchor='invoke-static {}, '+P+'RefreshHost;->begin()V'
        s=after(s,anchor,call('end()V'))
        live='iput-boolean v4, p0, '+P+'PlaybackController;->liveStream:Z'
        s=after(s,live,'if-eqz v4, :skip_live_v6\n    iget-object v6, p0, '+P+'PlaybackController;->connectionLimiter:'+P+
            'net/SingleConnectionLimiter;\n    invoke-virtual {v6}, '+P+'net/SingleConnectionLimiter;->getPermits()I\n    move-result v6\n    '+call('start(I)V','v6')+'\n    :skip_live_v6')
        a=s.index('    iget-object v6, p0, '+P+'PlaybackController;->connectionLimiter:',s.index('    :goto_b7\n    new-instance v2, Landroidx/media3/exoplayer/hls/HlsMediaSource$Factory;'))
        check('    :cond_d2\n' in s[a:], 'legacy HLS queue')
        s=(s[:a]+'    '+call('engaged()Z')+'\n    move-result v6\n    if-eqz v6, :classic_queue\n    '+
            call('wrap('+F+')'+F,'v5')+'\n    move-result-object v5\n    goto :cond_d2\n    :classic_queue\n'+s[a:])
        for k in ['stop','release']:s=entry(s,k,call('end()V'))
        for k,j in [('pausePlayback',1),('resumePlayback',0)]:
            s=entry(s,k,'const/4 v0, 0x'+str(j)+'\n    '+call('pause(Z)V','v0'))
        return s
    if name=='RefreshHost':
        return after(s,'    :cond_19\n    new-instance v0, Landroidx/media3/exoplayer/dash/DashMediaSource$Factory;',call('wrap('+F+')'+F,'p1')+'\n    move-result-object p1')
    if name=='LiveBody':
        return after(s,'invoke-interface {v0, v1}, '+D+';->open(Landroidx/media3/datasource/DataSpec;)J',call('attach('+D+';)V','v0'))
    if name=='ResilientDataSource':
        s=after(s,'.implements '+D+';','.implements Lcristal/voraz/Raw;')
        s=entry(s,'close',call('detach(Lcristal/voraz/Raw;)V','p0'))
        s=once(s,'.method public read([BII)I','.method public upstreamRead([BII)I')
        return s+'\n.method public read([BII)I\n    .registers 5\n    '+call('read(Lcristal/voraz/Raw;[BII)I','p0, p1, p2, p3')+'\n    move-result v0\n    return v0\n.end method\n'
    if name=='SingleConnectionLimiter':
        return entry(s,'acquire',call('permit()Z')+'\n    move-result v0\n    if-nez v0, :allowed_v6\n    return v0\n    :allowed_v6')
    if name=='TomaNet':
        s=entry(s,'status',call('status(I)V','p1'))
        return entry(s,'retry',call('retryGuard()V'))
    if name=='PressureSession':
        # v0..v6 are locals. p0 is v7 and p7 denotes provider rejection.
        new='''if-nez p7, :old_policy
    invoke-static {}, Lcristal/voraz/Wire;->burst()Z
    move-result v0
    if-nez v0, :boost_now
    invoke-static {}, Lcristal/voraz/Wire;->filled()Z
    move-result v0
    if-eqz v0, :old_policy
    int-to-long p3, p5
    goto :old_policy
    :boost_now
    const/4 v0, 0x5
    iput v0, p0, @level:I
    const-string v0, "VORAZ6"
    iput-object v0, p0, @cause:Ljava/lang/String;
    const-wide/16 v0, -0x1
    iput-wide v0, p0, @since:J
    const/4 v0, 0x0
    return v0
    :old_policy'''.replace('@',N+'PressureSession;->')
        s=entry(s,'sample',new)
        s=entry(s,'getStep',call('burst()Z')+'\n    move-result v0\n    if-eqz v0, :step_old\n    sget-object v0, Lcristal/voraz/Wire;->STEP:'+N+'Step;\n    return-object v0\n    :step_old')
        return entry(s,'prefetch',call('burst()Z')+'\n    move-result v0\n    if-eqz v0, :regular_prefetch\n    '+call('horizon(II)I','p1, p3')+'\n    move-result v0\n    return v0\n    :regular_prefetch')
    if name=='TomaRuntime':
        s=entry(s,'tick',call('observe('+PLAYER+'J)V','p0 .. p2','/range'))
        # Rank v8 already describes the selected track. Prevent N5 from triggering a track override.
        s=after(s,'invoke-interface {v10, v7}, Ljava/util/Collection;->add(Ljava/lang/Object;)Z',call('lockVariant()Z')+'\n    move-result v10\n    if-eqz v10, :regular_variant\n    return v8\n    :regular_variant')
        anchor='invoke-virtual {v5}, Lorg/json/JSONObject;->toString()Ljava/lang/String;'
        return once(s,anchor,call('report(Lorg/json/JSONObject;)V','v5')+'\n    '+anchor)
    raise ValueError(name)
def edit(work,dna,overlay):
    files=['UhdApplication','playback/TomaDna','playback/ContourLab','playback/BufferPolicy$Companion',
        'playback/LiveLoadControl','playback/PlaybackController','playback/LiveBody','playback/net/ResilientDataSource',
        'playback/net/SingleConnectionLimiter','net/TomaNet','net/PressureSession','playback/TomaRuntime','playback/RefreshHost']
    patch=[]
    for f in files:
        i=5 if f=='playback/RefreshHost' else 4
        rel=ROOT+f+'.smali'
        src=work/f's{i}'/rel
        original=src.read_text()
        result=hook(rel,original,dna,overlay)
        check(original!=result,f)
        dst=work/f'mod{i}'/rel
        dst.parent.mkdir(parents=True,exist_ok=True);dst.write_text(result)
        patch.extend(difflib.unified_diff(original.splitlines(True),result.splitlines(True),'a/'+rel,'b/'+rel,n=2))
    (work/'enlaces.diff').write_text(''.join(patch))
