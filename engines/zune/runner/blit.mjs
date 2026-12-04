// SPDX-License-Identifier: GPL-3.0-only
// XNA nearest-neighbour sprite composition over the pinned premultiplied RGBA buffers.
export function blitter(module) {
    return function(dst, width, height, src, stride, sx, sy, sw, sh,
                    x, y, ox, oy, scaleX, scaleY, angle, tint, flips) {
        if (!sw || !sh || !scaleX || !scaleY) return;
        const buf = module.HEAPU32, d = dst >>> 2, s = src >>> 2;
        const cos = Math.cos(angle), sin = Math.sin(angle);
        const left = -ox * scaleX, right = (sw - ox) * scaleX;
        const top = -oy * scaleY, bottom = (sh - oy) * scaleY;
        const x0 = Math.max(0, Math.floor(x + Math.min(cos*left,cos*right) + Math.min(-sin*top,-sin*bottom)));
        const x1 = Math.min(width, Math.ceil(x + Math.max(cos*left,cos*right) + Math.max(-sin*top,-sin*bottom)));
        const y0 = Math.max(0, Math.floor(y + Math.min(sin*left,sin*right) + Math.min(cos*top,cos*bottom)));
        const y1 = Math.min(height, Math.ceil(y + Math.max(sin*left,sin*right) + Math.max(cos*top,cos*bottom)));
        const tr = (tint >>> 16) & 255, tg = (tint >>> 8) & 255, tb = tint & 255, ta = tint >>> 24;
        const dx = cos / scaleX, dy = -sin / scaleY;
        for (let row=y0; row<y1; row++) {
            let u=ox+((x0+.5-x)*cos+(row+.5-y)*sin)/scaleX;
            let v=oy+(-(x0+.5-x)*sin+(row+.5-y)*cos)/scaleY;
            let target=d+row*width+x0;
            for (let col=x0; col<x1; col++,target++,u+=dx,v+=dy) {
                if (u<0 || v<0 || u>=sw || v>=sh) continue;
                const ix=sx+((flips&1) ? sw-1-(u|0) : (u|0));
                const iy=sy+((flips&2) ? sh-1-(v|0) : (v|0));
                const argb=buf[s+iy*stride+ix], a=argb>>>24;
                if (!a || !ta) continue;
                if (a===255 && tint===-1) { buf[target]=argb; continue; }
                const alpha=(a*ta/255)|0, inv=255-alpha, bg=buf[target];
                const r=Math.min(255,(((argb&255)*tr/255)|0)+(((bg&255)*inv/255)|0));
                const g=Math.min(255,((((argb>>>8)&255)*tg/255)|0)+((((bg>>>8)&255)*inv/255)|0));
                const b=Math.min(255,((((argb>>>16)&255)*tb/255)|0)+((((bg>>>16)&255)*inv/255)|0));
                buf[target]=((alpha+(((bg>>>24)*inv/255)|0))<<24)|(b<<16)|(g<<8)|r;
            }
        }
    };
}
