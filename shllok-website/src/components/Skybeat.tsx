"use client";
import Image from "next/image";
import { useEffect, useRef, useState } from "react";
const STYLES = ["Aurora", "Nebula", "Gradient", "Rays", "Waves", "Swirl", "Solid"];
const FS = `precision highp float; uniform vec2 r; uniform float t,s,o,k;
float h(vec2 p){return fract(sin(dot(p,vec2(127.1,311.7)))*43758.5);} float n(vec2 p){vec2 i=floor(p),f=fract(p);f=f*f*(3.-2.*f);return mix(mix(h(i),h(i+vec2(1,0)),f.x),mix(h(i+vec2(0,1)),h(i+vec2(1,1)),f.x),f.y);}
float f(vec2 p){return n(p)*.5+n(p*2.1+3.)*.3+n(p*4.3)*.2;}
vec3 sky(float m,vec2 u){ vec3 A=vec3(.09,.06,.3),B=vec3(.5,.18,.5),C=vec3(1.,.48,.35),D=vec3(1.,.82,.48); vec3 c=mix(mix(C,B,smoothstep(0.,.45,u.y)),A,smoothstep(.25,1.,u.y)); vec2 q=u-vec2(.5,.12); q.x*=r.x/r.y; float a=atan(q.y,q.x),d=length(q);
 if(m<.5){float w=f(vec2(u.x*3.+t*.06,t*.08)); float b=exp(-pow((u.y-.42-w*.4)*7.,2.)); float b2=exp(-pow((u.y-.35-f(vec2(u.x*4.-t*.05,9.))*.5)*9.,2.)); return c*.75+D*b*(.35+.5*n(vec2(u.x*34.,t*.5)))+C*b2*.6;}
 if(m<1.5){float w=f(u*vec2(4.,3.)+vec2(t*.04,0)+f(u*5.)); return mix(c*.6,D,pow(w,3.)*1.5)+B*pow(f(u*7.-t*.03),3.);}
 if(m<2.5) return mix(mix(D,C,smoothstep(0.,.3,u.y)),mix(B,A,smoothstep(.5,1.,u.y)),smoothstep(.15,.65,u.y));
 if(m<3.5) return c+D*pow(.5+.5*sin(a*18.+t*.4),3.)*exp(-d*1.3)*.65;
 if(m<4.5){float w=sin(u.x*9.+t*.5+sin(u.y*10.))*.04; float l=.5+.5*sin((u.y+w)*38.-t*.8); return mix(c,D,l*l*.45*(1.-u.y));}
 if(m<5.5){float w=.5+.5*sin(a*3.+log(d+.05)*9.-t*.6); return mix(c*.8,mix(C,D,w),w*w*exp(-d*.9)*.9);}
 return C*.85;}
void main(){vec2 u=gl_FragCoord.xy/r; vec3 c=mix(sky(o,u),sky(s,u),smoothstep(0.,1.,k*1.5-u.x*.5)); c+=(h(u*900.)-.5)*.015; gl_FragColor=vec4(c,1.);}`;
export default function Skybeat() {
  const cv = useRef<HTMLCanvasElement>(null), st = useRef({ s: 0, o: 0, k: 1 });
  const [s, set] = useState(0);
  useEffect(() => {
    const c = cv.current!, g = c.getContext("webgl"); if (!g) return;
    const mk = (type: number, src: string) => { const x = g.createShader(type)!; g.shaderSource(x, src); g.compileShader(x); return x; };
    const p = g.createProgram()!; g.attachShader(p, mk(g.VERTEX_SHADER, "attribute vec2 a;void main(){gl_Position=vec4(a,0,1);}")); g.attachShader(p, mk(g.FRAGMENT_SHADER, FS)); g.linkProgram(p); g.useProgram(p);
    g.bindBuffer(g.ARRAY_BUFFER, g.createBuffer()); g.bufferData(g.ARRAY_BUFFER, new Float32Array([-1, -1, 3, -1, -1, 3]), g.STATIC_DRAW); g.enableVertexAttribArray(0); g.bindAttribLocation(p, 0, "a"); g.vertexAttribPointer(g.getAttribLocation(p, "a"), 2, g.FLOAT, false, 0, 0);
    const L = (n: string) => g.getUniformLocation(p, n), u = { r: L("r"), t: L("t"), s: L("s"), o: L("o"), k: L("k") };
    const still = matchMedia("(prefers-reduced-motion: reduce)").matches; let raf = 0, vis = false, last = 0;
    const draw = (t: number) => {
      const w = Math.round(c.clientWidth), h = Math.round(c.clientHeight); if (c.width !== w || c.height !== h) { c.width = w; c.height = h; g.viewport(0, 0, w, h); }
      const q = st.current; q.k = still ? 1 : Math.min(1, q.k + Math.min(50, t - last) / 900); last = t;
      g.uniform2f(u.r, w, h); g.uniform1f(u.t, still ? 3 : t / 1000); g.uniform1f(u.s, q.s); g.uniform1f(u.o, q.o); g.uniform1f(u.k, q.k); g.drawArrays(g.TRIANGLES, 0, 3);
      if (vis) raf = requestAnimationFrame(draw);
    };
    const io = new IntersectionObserver(([e]) => { cancelAnimationFrame(raf); vis = e.isIntersecting; if (vis) raf = requestAnimationFrame(draw); }); io.observe(c);
    return () => { io.disconnect(); vis = false; cancelAnimationFrame(raf); };
  }, []);
  return (
    <div className="glass overflow-hidden">
      <div className="relative h-[440px] md:h-[540px]"><canvas ref={cv} className="absolute inset-0 h-full w-full bg-plum" aria-hidden="true" />
        <div className="absolute inset-x-0 top-[24%] flex items-center justify-center gap-5 px-5"><svg viewBox="0 0 120 120" className="w-24 rounded-2xl shadow-2xl md:w-36" role="img" aria-label="Album cover with a setting sun"><rect width="120" height="120" fill="#5a2a7a" /><rect y="62" width="120" height="58" fill="#1d1450" /><path d="M30 62a30 30 0 0 1 60 0z" fill="#ffc56b" /><g fill="#ff9e6b"><rect x="30" y="68" width="60" height="3" rx="1.5" /><rect x="36" y="77" width="48" height="3" rx="1.5" /><rect x="43" y="86" width="34" height="3" rx="1.5" /></g></svg>
          <div className="shade min-w-0"><p className="text-sm">Now playing</p><p className="sora text-3xl font-semibold md:text-5xl">First Light</p><p className="md:text-lg">Sun Client</p><div className="mt-4 h-1.5 w-full max-w-56 rounded-full bg-white/35"><div className="h-full w-2/5 rounded-full bg-white" /></div></div></div>
        <svg className="absolute inset-x-0 bottom-0 h-[22%] w-full" preserveAspectRatio="none" viewBox="0 0 48 10" aria-hidden="true" shapeRendering="crispEdges"><path fill="#1a1030" d="M0 10V6h3V5h4V4h4V3h3v1h3v2h4v1h5V6h4V5h3V3h3V2h4v1h3v2h5v5z" /></svg>
        <div className="absolute inset-x-4 bottom-5 flex justify-center"><div className="seg" role="group" aria-label="Sky style">{STYLES.map((x, i) => <button key={x} aria-pressed={s === i} onClick={() => { if (i === s) return; st.current = { o: s, s: i, k: 0 }; set(i); }}>{x}</button>)}</div></div></div>
      <div className="grid md:grid-cols-[1fr_1.2fr]"><p className="p-7 text-lg leading-relaxed text-mist md:p-10"><b className="font-semibold text-snow">It's in the game, too.</b> Skybeat reads your current song from Spotify or Apple Music and repaints the whole sky from its cover. Look up to see it. Available on 1.8.9.</p><Image src="/shots/skybeat.webp" alt="Skybeat in game: the song floating in a purple and gold sky" width={1600} height={900} sizes="(max-width:768px) 100vw, 640px" className="h-full w-full object-cover" /></div>
    </div>);
}
