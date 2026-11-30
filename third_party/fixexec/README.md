# fixexec

`fixexec.so` is the aarch64 JVM shim bundled with the Androc Android toolchain.
It makes the JVM's `mprotect(RW -> RWX)` request work under Android's seccomp/SELinux
by remapping the pages at their original address. It is preloaded with
`LD_PRELOAD=/usr/local/lib/fixexec.so` (the toolchain environment sets this only
where needed; the JVM still uses the normal Alpine JDK).

The original C source was not preserved when the old `android-2-4` pack was
hand-built. This binary was extracted from that pack so new packs no longer
depend on it:

- architecture: aarch64
- size: 8144 bytes
- sha256: `21f029dd4b00a6416240988887b51a9ab152cfc51e9b052c1e7eac2d12467e4b`

Replace it with a reproducible rebuild if the source is recovered.
