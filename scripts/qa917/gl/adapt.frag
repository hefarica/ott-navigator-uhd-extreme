// Cristal 921 APE. One SDR pass. Pixel centres in 16.16 pixel units.
// All sampling is highp. Native path and the 90511 program are separate.
precision highp float;
precision highp int;
varying highp vec2 uv;
uniform highp sampler2D uTex;
uniform highp sampler2D uPrev;
uniform vec2 uStep;
uniform vec2 uOutput;
uniform float uMask;
uniform float uMode;
uniform vec4 uApe;
uniform float uNoise;
uniform float uDetail;
uniform float uHistory;
float Y(vec3 x){return dot(x,vec3(.2126,.7152,.0722));}
bool enabled(float b){return mod(floor(uMask/b),2.0)>0.5;}
float V(vec2 p){return Y(texture2D(uTex,p).rgb);}
float sq(float v){return v*v;}
float bilateral(float v){return 1.0/(1.0+sq(v*42.0));}
float l3(float r){
    if(abs(r)<0.00001)return 1.0;
    float a=3.14159265*r;
    return 3.0*sin(a)*sin(a/3.0)/(a*a);
}
// Separable product with 6x6 support, applied only on non-flatness regions.
// Fixed Lanczos-3 coefficients at exact 2x and 3x phases save repeated transcendentals.
float tapL(int i,float frac){
    float q=min(frac,1.0-frac);
    int k=frac>.5?1-i:i;
    if(abs(q-.25)<.00001)return k==-2?.03011229:k==-1?-.13327464:k==0?.89277077:k==1?.27101057:k==2?-.06799726:.00737827;
    if(abs(q-.33333333)<.00001)return k==-2?.03121603:k==-1?-.14646632:k==0?.81387552:k==1?.38239641:k==2?-.09373845:.01271681;
    if(q<.00001)return k==0?1.0:0.0;
    return l3(float(i)-frac);
}
float max3(vec3 a){return max(max(a.x,a.y),a.z);}
float trust(vec3 delta){return 1.-smoothstep(.025,.14,max3(abs(delta)));}
float integerScale(vec2 base, vec2 f){
    float sum=0.0, den=0.0;
    for(int j=-2;j<=3;++j){
        float b=tapL(j,f.y);
        for(int i=-2;i<=3;++i){
            float k=b*tapL(i,f.x);
            sum+=k*V(base+vec2(float(i),float(j))*uStep);
            den+=k;
        }
    }
    return sum/max(den,.0001);
}
// Directional 12-tap EASU adaptation for SDR luminance (no chroma lobes).
float fractionalScale(vec2 base,vec2 f,vec2 dir,float edge){
    float stretch=dot(dir,dir)/max(max(abs(dir.x),abs(dir.y)),.0001);
    vec2 ext=vec2(1.0+(stretch-1.0)*edge,1.0-.5*edge);
    float lob=.5-.29*edge, sum=0.0, den=0.0;
    for(int j=-1;j<=2;j++){
        for(int i=-1;i<=2;i++){
            if((i==-1||i==2)&&(j==-1||j==2))continue;
            vec2 o=vec2(float(i),float(j));
            vec2 d=o-f;
            vec2 z=vec2(dot(d,dir),dot(d,vec2(-dir.y,dir.x)))*ext;
            float r=min(dot(z,z),1.0/lob);
            float w=(1.5625*sq(.4*r-1.0)-.5625)*sq(lob*r-1.0);
            sum+=V(base+o*uStep)*w; den+=w;
        }
    }
    return sum/max(.001,den);
}
void main(){
    // Split quotient and remainder before shifting to avoid overflow on a 4K canvas.
    ivec2 dst=ivec2(uOutput);
    ivec2 src=ivec2(floor(1.0/uStep+.5));
    ivec2 num=(ivec2(floor(uv*uOutput))*2+1)*src+dst;
    ivec2 den=dst*2;
    ivec2 whole=num/den;
    ivec2 frac16=((num-whole*den)*65536+dst)/den;
    highp vec2 phase=vec2(frac16)*(1.0/65536.0);
    highp vec2 base=(vec2(whole)-.5)*uStep;
    highp vec2 at=base+phase*uStep;
    vec3 rgb=texture2D(uTex,at).rgb;
    float c=Y(rgb);
    float motion=0.0;
    if(uHistory>.5) motion=smoothstep(.025,.11,abs(c-Y(texture2D(uPrev,at).rgb)));
    vec2 dx=vec2(uStep.x,0.),dy=vec2(0.,uStep.y);
    vec3 north=texture2D(uTex,at-dy).rgb,south=texture2D(uTex,at+dy).rgb;
    vec3 east=texture2D(uTex,at+dx).rgb,west=texture2D(uTex,at-dx).rgb;
    float n=Y(north),s=Y(south),e=Y(east),w=Y(west);
    vec4 trusts=vec4(trust(north-rgb),trust(south-rgb),trust(west-rgb),trust(east-rgb));
    vec3 meanRGB=(rgb+trusts.x*north+trusts.y*south+trusts.z*west+trusts.w*east)/(1.+dot(trusts,vec4(1.)));
    vec3 fine=rgb-meanRGB;
    float meanY=Y(meanRGB);
    float noiseGate=smoothstep(.002,.02,max3(abs(fine)));
    float lo=min(c,min(min(n,s),min(e,w))), hi=max(c,max(max(n,s),max(e,w)));
    float span=hi-lo;
    float av=(n+s+e+w)*.25;
    vec2 grad=vec2(e-w,s-n);
    float a=max(abs(grad.x),abs(grad.y));
    float coherence=smoothstep(.30,.72,a/max(span,1.e-5));
    float flatness=1.0-smoothstep(.018,.071,span);
    vec2 chroma=rgb.rb-vec2(c);
    float skin=smoothstep(.014,.065,chroma.x)*(1.0-smoothstep(.155,.29,chroma.x))*
        smoothstep(.012,.060,-chroma.y)*(1.0-smoothstep(.22,.34,-chroma.y));
    float turf=smoothstep(.014,.08,rgb.g-max(rgb.r,rgb.b));
    float logo=smoothstep(.035,.115,span)*(.86+.14*(1.0-motion));
    float stableMark=smoothstep(.025,.05,a)*(1.-motion)*smoothstep(.065,.115,span);
    logo=max(logo,stableMark);
    float bright=1.-smoothstep(.85,1.,c);
    float edgeGuard=1.-smoothstep(.06,.35,span);
    float safe=(1.0-logo)*(1.0-.78*skin);
    float tones=bright*(1.-skin)*(1.-logo)*smoothstep(.02,.13,c);
    float visibility=clamp(.65+uApe.x*1.6,.68,1.15);
    float coeff=clamp(.64+uNoise,.64,1.0);
    float clean=c;
    // Flat shadows only. Constant regions remain exactly constant.
    if(enabled(2.0))clean+=(.22+.4*uApe.x)*(av-c)*flatness*(1.-smoothstep(.08,.37,c))*safe*(1.0-turf);
    // 914. Rational bilateral. Veto grass, text and high-motion edges.
    if(enabled(1.0)||enabled(64.0)){
        vec4 delta=vec4(n,s,w,e)-c;
        vec4 weight=trusts*vec4(bilateral(delta.x),bilateral(delta.y),bilateral(delta.z),bilateral(delta.w));
        float sum=dot(delta,weight), den=dot(weight,vec4(1.0));
        if(flatness>.25&&!enabled(64.0)){
            vec4 more=vec4(V(at-dx-dy),V(at+dx-dy),V(at-dx+dy),V(at+dx+dy))-c;
            vec4 q=.80*vec4(bilateral(more.x),bilateral(more.y),bilateral(more.z),bilateral(more.w));
            sum+=dot(more,q);den+=dot(q,vec4(1.));
        }
        // Wider, range-gated cross on genuinely flat patches only. Four bilinear
        // pairs span a larger radius without mixing edges or creating frame history.
        if(!enabled(64.0)&&flatness>.80&&turf<.10&&skin<.10&&motion<.3){
            vec2 d1=3.5*dx+1.5*dy,d2=3.5*dy-1.5*dx;
            vec2 d3=3.5*dx-1.5*dy,d4=3.5*dy+1.5*dx;
            vec4 x1=vec4(V(at+d1),V(at-d1),V(at+d2),V(at-d2))-c;
            vec4 x2=vec4(V(at+d3),V(at-d3),V(at+d4),V(at-d4))-c;
            vec4 a1=1.-smoothstep(vec4(.008),vec4(.029),abs(x1));
            vec4 a2=1.-smoothstep(vec4(.008),vec4(.029),abs(x2));
            sum+=4.*(dot(x1,a1)+dot(x2,a2));
            den+=4.*dot(a1+a2,vec4(1.));
        }
        float strength=(uMode>4.5?.86:1.06)*(.84+.16*coeff)*(.90+.53*uApe.x)*safe*flatness*(1.0-turf)*(1.-.40*motion);
        // 915 has its own mobile noise policy, including low-contrast grass.
        // Never apply the HD-cleaning profile to sport.
        if(enabled(64.0)){
            vec4 sw=1.0/(1.0+delta*delta*245.0);
            sum=dot(sw,delta);den=dot(sw,vec4(1.0));
        }
        // Local anti-blocking removes tiny fully bounded seams, never crosses colored lines.
        if(enabled(64.)){
            vec4 surround=vec4(V(at-dx-dy),V(at+dx-dy),V(at-dx+dy),V(at+dx+dy))-c;
            vec4 near=1.0/(1.+surround*surround*340.);
            sum+=dot(surround,near);den+=dot(near,vec4(1.));
            float weakTexture=1.-smoothstep(.023,.080,span);
            strength=clamp(.98+.6*uApe.x,.99,1.12)*weakTexture*(1.-.15*coherence)*(1.-.95*logo);
            strength*=(1.-.20*turf*coherence)*(1.-.94*smoothstep(.018,.037,a));
        }
        clean+=clamp(sum/(1.0+den)*strength,-.014,.014);
        float deblock=(1.-smoothstep(.009,.04,span))*(1.-coherence)*visibility;
        clean+=clamp(meanY-clean,-.0039,.0039)*.25*deblock*safe*(1.-turf);
    }
    float normal=abs(grad.x)>abs(grad.y)?.5*(e+w):.5*(s+n);
    float diag=av;
    float rec=0.0;
    if(enabled(4.0)||enabled(32.0)){
        float nw=V(at-dx-dy),se=V(at+dx+dy),ne=V(at+dx-dy),sw=V(at-dx+dy);
        diag=.25*(nw+ne+se+sw);
        float across=abs(nw-se)<abs(ne-sw)?.5*(ne+sw):.5*(nw+se);
        normal=mix(normal,across,.5*smoothstep(.3,.7,min(abs(grad.x),abs(grad.y))/max(a,.0001)));
        if(enabled(4.0))rec=.14*(c-normal)*coherence*smoothstep(.025,.095,span)*safe*(1.0-turf);
    }
    float y=clean+rec*noiseGate*edgeGuard*(.5+uApe.y);
    if(enabled(8.)&&span>.002){
        vec2 scale=uOutput*uStep;
        vec2 dir=length(grad)<.0001?vec2(1.,0.):normalize(grad);
        float edge=coherence*smoothstep(.02,.12,span);
        float target=all(lessThan(abs(scale-floor(scale+.5)),vec2(.001)))?
            integerScale(base,phase):fractionalScale(base,phase,dir,edge);
        y+=(clamp(target,lo,hi)-c)*(1.-.24*logo);
    }
    // 915. Limit gain in skin and high-frequency grass. No second sharpening pass.
    float gain=0.;
    float contrast=smoothstep(.014,.085,span);
    if(enabled(16.)){
        float mn=min(min(n,s),min(e,w)),mx=max(max(n,s),max(e,w));
        float peak=clamp(min(mn/max(4.*mx,.0001),(1.-mx)/max(4.-4.*mn,.0001)),0.,.1875);
        float lobe=peak*min(.62,.31+uDetail);
        gain=clamp(lobe*(4.*y-4.*av)/max(1.-4.*lobe,.25),-.00784,.00784)*contrast;
        if(enabled(64.0))gain=clamp((c-normal)*(1.34+.42*uDetail+uApe.y*.35)*contrast*coherence,-.0115,.0115)*(1.-.22*turf);
    } else if(enabled(32.)){
        // 916 DETAIL only. Directional and diagonal contributions share one cap.
        float k=(.34+uDetail)*contrast*(.2+.8*coherence)*(1.-.6*flatness);
        k*=1.22*(1.-.42*smoothstep(.84,.98,c))*(1.-.40*smoothstep(.84,.98,1.-c));
        gain=clamp(k*(y-normal)+(.34+uDetail)*.084*contrast*(1.-flatness)*(c-diag),-.005882,.005882);
    }
    // One gain budget for reconstruction + sharpening + microcontrast, gated by scene evidence.
    float gate=mix(.18,.85,edgeGuard)*noiseGate*bright;
    float micro=clamp((clean-meanY)*uApe.w*.35*edgeGuard,-.025,.025)*noiseGate;
    float influence=enabled(64.)?clamp(1.02+.55*uApe.y,1.01,1.17):mix(.78,1.,gate)*(.85+.65*uApe.y);
    if(enabled(64.))influence*=mix(.02,1.,smoothstep(.019,.035,a));
    float fineGain=gain*influence+micro;
    y=clamp(y+fineGain*safe*(1.-.16*skin),lo,hi);
    if(enabled(64.0)&&!enabled(8.))y=c+clamp(y-c,-.0116,.0116);
    // Chroma stays bilinear. HDR and Dolby Vision never enter this program.
    highp vec2 px=floor(uv*uOutput);
    float dither=(fract(dot(mod(px,vec2(8.)),vec2(.625,.375))+.0625)-.5)*.62/255.;
    if(enabled(2.)) y+=dither*flatness*smoothstep(.001,.005,span)*(1.-smoothstep(.10,.36,c));
    float shift=clamp(y-c,-min(rgb.r,min(rgb.g,rgb.b)),1.-max(rgb.r,max(rgb.g,rgb.b)));
    // Krystal 920 chroma residual with BT.709 compensation. Never blur luma through a colour correction.
    vec3 deltaC=clamp(vec3(c-meanY)-fine,vec3(-.00784),vec3(.00784));
    float chromaDenoise=min(.4675,1.9*uApe.x)*flatness*(1.-coherence)*safe*(1.-turf);
    vec3 color=rgb-vec3(c)+(deltaC-vec3(Y(deltaC)))*chromaDenoise;
    float high=max3(rgb),range=high+max3(-rgb);
    float vibrance=.25*uApe.z*smoothstep(.015,.08,range)*(1.-smoothstep(.15,.75,range/max(high,.05)));
    color*=1.+vibrance*tones*(1.-.65*turf);
    // Fit the available gamut by a common multiplier so chromatic hue does not rotate.
    float targetY=c+shift;
    float fit=min(1.,min(targetY/max(max3(-color),.00001),(1.-targetY)/max(max3(color),.00001)));
    vec3 result=vec3(targetY)+color*fit;
    // A sports correction cannot stretch a low-contrast signal by more than three codes.
    if(!enabled(8.)&&uMode>1.5&&uMode<4.5)result=rgb+clamp(result-rgb,vec3(-.0116),vec3(.0116));
    gl_FragColor=vec4(clamp(result,0.,1.),1.);
}
