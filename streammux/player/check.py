#!/usr/bin/env python3
"""check.py LIBMPV [DIRECTORY]: opens a film like StreamMux's in its middle, as when a viewer goes on
with it. FFmpeg before 8.0 runs to the film's end instead, without an error (see mov-seek.patch)."""
import ctypes, functools, http.server, os, pathlib, sys, threading, time

library = pathlib.Path(sys.argv[1])
film = pathlib.Path(__file__).resolve().parent / "film"
if os.name == "nt":
    for folder in {library.resolve().parent, *map(pathlib.Path, sys.argv[2:])}:
        os.add_dll_directory(str(folder))


class Quiet(http.server.SimpleHTTPRequestHandler):
    def log_message(self, *_):
        pass


server = http.server.ThreadingHTTPServer(("127.0.0.1", 0), functools.partial(Quiet, directory=str(film)))
threading.Thread(target=server.serve_forever, daemon=True).start()

mpv = ctypes.CDLL(sys.argv[1])
mpv.mpv_create.restype = ctypes.c_void_p
player = ctypes.c_void_p(mpv.mpv_create())
for name, value in {"vo": "null", "ao": "null", "keep-open": "yes", "demuxer": "lavf", "start": "12"}.items():
    assert mpv.mpv_set_option_string(player, name.encode(), value.encode()) >= 0, name
assert mpv.mpv_initialize(player) >= 0
command = (ctypes.c_char_p * 3)(b"loadfile", f"http://127.0.0.1:{server.server_port}/film.m3u8".encode(), None)
assert mpv.mpv_command(player, command) >= 0


def position():
    value = ctypes.c_double(-1)
    mpv.mpv_get_property(player, b"time-pos", 5, ctypes.byref(value))
    return value.value


until = time.time() + 30
while position() < 12.5 and time.time() < until:
    time.sleep(0.2)
reached = position()
print(f"opened at 12 s of 24 s, now at {reached:.1f} s")
sys.exit(0 if 12 <= reached < 18 else "the film did not go on from where it was")
