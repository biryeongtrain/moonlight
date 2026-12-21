// Point sources ignore orientation. A reserved heading identifies one of the
// 16 clipped QFX path segments. Its midpoint sphere was culled by Chroma.
bool beam=shape==0 && param.b==77 && param.g>=96 && param.g<112 && opCount>0;
moonLight=beam || (shape==0 && param.g==94 && param.b==77);
if (beam) {
    int index=param.g-96;
    if(index>=opData(0).b)continue;
    int j=256+8*index;
    vec3 a0=opPoint(j), path=opPoint(j+3)-a0;
    float d2=dot(path,path);
    if(d2<.0004)continue;
    float u=clamp(dot(pos-a0,path)/d2,0.,1.);
    radius=3.6;
    float len=sqrt(d2);
    float inset=min(.45,.035/len);
    lamp=a0+path*clamp(u,inset,1.-inset);
    float gap=length(pos-lamp);
    if(gap>=radius)continue;
    envelope=min(1.,len/(gap+.6));
}
