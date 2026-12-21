// Point lights in this scene carry a signature in their otherwise unused direction.
// All coordinates below are in QFX's receiver-relative space, in blocks.
bool moonLight = false;
float moonMax(vec3 v) { return max(v.x, max(v.y,v.z)); }

// Signed separation of a segment and a box, including the three cross axes.
// Using a penumbra on this distance keeps subpixel silhouettes stable in motion.
float moonBox(vec3 centre, vec3 halfSize, vec3 d, vec3 dir) {
    vec3 m=centre-0.5*d;
    float axes=moonMax(abs(m)-halfSize-0.5*abs(d));
    vec3 q=abs(dir);
    vec3 r=q.yzx*halfSize.zxy+q.zxy*halfSize.yzx;
    vec3 scale=inversesqrt(max(vec3(.0001),1.-dir*dir));
    vec3 sep=(abs(cross(m,dir))-r)*scale;
    return max(axes,moonMax(mix(sep,vec3(-10.),step(vec3(.99994),q))));
}

float moonPlayer(vec3 c, vec3 dir, float dist, float halfHeight) {
    float t=clamp(dot(c,dir),0.,dist);
    vec3 diff=c-dir*t;
    if(dot(diff,diff)>1.36 || t<.04)return 1.;
    vec2 right=normalize(axisU.xz);
    vec2 front=vec2(-right.y,right.x);
    vec3 p=vec3(dot(c.xz,right),c.y,dot(c.xz,front));
    vec3 l=vec3(dot(dir.xz,right),dir.y,dot(dir.xz,front));
    vec3 d=l*dist;
    float h=halfHeight;
    float crouch=1.-smoothstep(.75,.9,h);
    float head=moonBox(p+vec3(0.,h-.245,.105*crouch),vec3(.246,.25,.246),d,l);
    float chest=moonBox(p+vec3(0.,.06,0.),vec3(.453,h-.526,.147),d,l);
    vec3 leg=p-vec3(0.,h-.34,0.);
    float legs=moonBox(leg,vec3(.235,.354,.138),d,l);
    float edge=.018+.089*t/max(dist,.01);
    return smoothstep(-edge,edge,min(min(head,chest),legs));
}
