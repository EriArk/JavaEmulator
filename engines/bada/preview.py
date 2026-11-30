# SPDX-License-Identifier: GPL-3.0-only
"""Loopback-only screen and touch for the standalone device check."""

import json
import queue
import secrets
import struct
import threading
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

PAGE = b"""<!doctype html><meta name="viewport" content="width=device-width,initial-scale=1">
<style>*{box-sizing:border-box}body{margin:0;background:#000;color:#fff;font:18px sans-serif}
main{position:fixed;inset:0;display:grid;place-items:center}
img{max-height:100dvh;max-width:100vw;width:auto;height:100dvh;object-fit:contain;touch-action:none}
</style>
<main><img draggable="false" alt=""></main><script>
const img=document.querySelector('img');
let serial=0,input=Promise.resolve();
function event(kind,e){
 const r=img.getBoundingClientRect();
 const w=img.naturalWidth,h=img.naturalHeight;if(!w||!h)return;
 const scale=Math.min(r.width/w,r.height/h);
 const x=Math.min(w-1,Math.max(0,Math.floor((e.clientX-r.left-(r.width-w*scale)/2)/scale)));
 const y=Math.min(h-1,Math.max(0,Math.floor((e.clientY-r.top-(r.height-h*scale)/2)/scale)));
 const body=JSON.stringify([kind,x,y]);
 input=input.then(()=>fetch('touch',{method:'POST',body})).catch(()=>{});
}
img.onpointerdown=e=>{img.setPointerCapture(e.pointerId);event('down',e)};
img.onpointermove=e=>{if(img.hasPointerCapture(e.pointerId))event('move',e)};
img.onpointerup=e=>event('up',e);img.onpointercancel=e=>event('up',e);
async function poll(){
 try{
  const s=await (await fetch('state',{cache:'no-store'})).json();
  if(s.frame!==serial){serial=s.frame;img.src='frame?v='+serial}

 }finally{setTimeout(poll,55)}
}
poll();
</script>"""


class Preview:
    def __init__(self, port, width, height):
        self.events = queue.Queue(256)
        self.frame = (0, b"")
        self.contact = (False, 0, 0)
        prefix = "/" + secrets.token_hex(16) + "/"
        preview = self

        class Request(BaseHTTPRequestHandler):
            def log_message(self, *_):
                pass

            def reply(self, status, mime, data=b""):
                self.send_response(status)
                self.send_header("Content-Type", mime)
                self.send_header("Cache-Control", "no-store")
                self.send_header("Content-Length", str(len(data)))
                self.end_headers()
                self.wfile.write(data)

            def do_GET(self):
                path = self.path.partition("?")[0]
                if path == prefix:
                    self.reply(200, "text/html", PAGE)
                elif path == prefix + "state":
                    frame, _ = preview.frame
                    state = {"frame": frame}
                    self.reply(200, "application/json", json.dumps(state).encode())
                elif path == prefix + "frame":
                    self.reply(200, "image/png", preview.frame[1])
                else:
                    self.send_error(404)

            def do_POST(self):
                if self.path != prefix + "touch":
                    self.send_error(404)
                    return
                try:
                    length = int(self.headers.get("Content-Length", 0))
                    if not 0 < length < 80:
                        raise ValueError
                    kind, x, y = json.loads(self.rfile.read(length))
                    if (
                        kind not in ("down", "up", "move")
                        or type(x) != int
                        or type(y) != int
                    ):
                        raise ValueError
                    if not 0 <= x < width or not 0 <= y < height:
                        raise ValueError
                    preview.events.put((kind, x, y), timeout=0.5)
                except (ValueError, TypeError, queue.Full):
                    self.send_error(400)
                    return
                self.reply(204, "text/plain")

        self.server = ThreadingHTTPServer(("127.0.0.1", port), Request)
        self.thread = threading.Thread(target=self.server.serve_forever, daemon=True)
        self.thread.start()
        print(f"Preview http://127.0.0.1:{self.server.server_port}{prefix}", flush=True)

    def install(self, host, emu):
        event = emu.malloc(16)
        last_frame = -1

        def update(g):
            nonlocal last_frame
            if last_frame == g.frames:
                return 0
            try:
                kind, x, y = self.events.get_nowait()
            except queue.Empty:
                return 0
            last_frame = g.frames
            pressed = kind != "up"
            self.contact = pressed, x, y
            motion = kind == "move"
            pair = host.callbacks.get(("s3ePointerRegister", int(motion)))
            if pair and pair[0]:
                payload = (
                    struct.pack("<ii", x, y)
                    if motion
                    else struct.pack("<iiii", 0, pressed, x, y)
                )
                g.uc.mem_write(event, payload)
                yield (pair[0], (event, pair[1]))
                if not motion:
                    print("Pointer", kind, x, y, "frame", g.frames, flush=True)
            return 0

        device_yield = emu.handlers["s3eDeviceYield"]

        def pump(g):
            device_yield(g)
            return (yield from update(g))

        emu.handlers["s3eDeviceYield"] = pump
        emu.handlers["s3ePointerUpdate"] = update
        emu.handlers["s3ePointerGetX"] = lambda g: self.contact[1]
        emu.handlers["s3ePointerGetY"] = lambda g: self.contact[2]
        emu.handlers["s3ePointerGetState"] = lambda g: int(self.contact[0])

    def close(self):
        self.server.shutdown()
        self.server.server_close()
        self.thread.join()
