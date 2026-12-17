package cristal.krystal;

/** The Media3 HDR working texture is linear BT.2020. All channels share
 * the same local gain. Leave transfer functions and the output to Media3. */
final class HdrShader {
    static final String VERTEX =
        "attribute vec2 aPosition;\n" +
        "varying highp vec2 uv;\n" +
        "void main(){gl_Position=vec4(aPosition,0.,1.);uv=0.5*(aPosition+1.);}\n";
    static final String FRAGMENT =
        "precision highp float;\n" +
        "varying highp vec2 uv;\n" +
        "uniform highp sampler2D uTex;\n" +
        "uniform vec2 uStep;\n" +
        "uniform vec4 uApe;\n" +
        "uniform float uNoise, uDetail, uMask, uMode;\n" +
        "float luma(vec3 a){return dot(a,vec3(0.2627,0.6780,0.0593));}\n" +
        "float sampleY(vec2 p){return luma(texture2D(uTex,p).rgb);}\n" +
        "float bitOn(float b){return mod(floor(uMask/b),2.);}\n" +
        "void main(){\n" +
        "    vec4 src=texture2D(uTex,uv);\n" +
        "    float c=luma(src.rgb);\n" +
        "    if(c<=0.000001 || uNoise+uDetail<=0.){gl_FragColor=src;return;}\n" +
        "    vec2 x=vec2(uStep.x,0.),z=vec2(0.,uStep.y);\n" +
        "    float n=sampleY(uv-z),s=sampleY(uv+z),e=sampleY(uv+x),w=sampleY(uv-x);\n" +
        "    float lo=min(c,min(min(n,s),min(e,w)));\n" +
        "    float hi=max(c,max(max(n,s),max(e,w)));\n" +
        "    float avg=.25*(n+s+e+w);\n" +
        "    float ref=max(c,.012);\n" +
        "    vec2 grad=abs(vec2(e-w,s-n))/ref;\n" +
        "    float peak=max(grad.x,grad.y);\n" +
        "    float span=(hi-lo)/ref;\n" +
        "    float calm=(1.-smoothstep(.065,.25,span))*(1.-smoothstep(.04,.15,peak));\n" +
        "    float edge=smoothstep(.09,.35,peak)*smoothstep(.35,.8,peak/max(.0001,span));\n" +
        "    float normal=mix(.5*(n+s),.5*(w+e),smoothstep(-.08,.08,grad.x-grad.y));\n" +
        "    float activeApe=step(.5,uMode)*step(.5,uMask);\n" +
        "    float clean=uNoise*(1.+activeApe*(.35+.65*bitOn(1.))*uApe.x);\n" +
        "    float detail=uDetail*(1.+activeApe*(.55*uApe.y*bitOn(16.)+.25*uApe.w));\n" +
        "    float delta=(avg-c)*clean*calm+(c-normal)*detail*edge;\n" +
        "    float limit=.016*c;\n" +
        "    float t=clamp(c+clamp(delta,-limit,limit),lo,hi);\n" +
        "    gl_FragColor=vec4(src.rgb*(t/c),src.a);\n" +
        "}\n";
}
