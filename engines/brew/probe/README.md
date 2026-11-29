# Classic handset BREW module probe

This command-line diagnostic runs a flat ARM module under Unicorn, obtains the applet class from its MIF, delivers applet events and captures the guest's framebuffer. It supports a subset of the classic handset ABI, 8-bit BMP resources in a single BAR, a single outstanding timer and a 240 × 320 display. An unimplemented host service stops the run and prints its interface, offset and caller. The probe has no audio or save implementation.

Use the [Unicorn revision pinned for MRE](../../mre/README.md). Point `CC` at the target compiler, `UC_HEADERS` at Unicorn's include directory, and `UC_LIB` at the matching library directory. From this directory run:

```sh
"$CC" -std=c11 -Wall -Wextra -Werror -O2 mod_probe.c resources.c screen.c \
  -I"$UC_HEADERS" -L"$UC_LIB" -lunicorn -o mod-probe
```

Place the executable, its target libunicorn.so and your own unpacked game files in a test directory on the target. Preserve the BAR's original basename. For a repeatable comparison, use the same timer count with and without key presses:

```sh
export LD_LIBRARY_PATH=.
./mod-probe Asteroids.mif asteroids.mod asteroids.bar --ticks 88 --last idle.ppm
./mod-probe Asteroids.mif asteroids.mod asteroids.bar --ticks 88 \
  --press 10:e035 --press 40:e035 --press 80:e035 --first title.ppm --last keyed.ppm
```

Each press specifies a zero-based timer tick and a hexadecimal BREW key. The guest receives key down and key at that tick and key up at the next. A successful exit describes only the supplied sequence. [Device results](../../../docs/checks/2026-11-29-brew.md)
