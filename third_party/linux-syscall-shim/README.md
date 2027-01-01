# linux syscall shim

Adapted from [Soodok/Deepseek-Harness-Local-Android](https://github.com/Soodok/Deepseek-Harness-Local-Android)
(MIT), commit `bc0f9aaaaa4adb8cf210b0275d1846a8273f96be0`.

Source: `app/src/main/cpp/dsh_alpine.c` in the upstream repository.
Androc adaptations: GCC-compatible bare-syscall stubs, Androc default PATH/SHELL,
`ANDROC_EXEC_ID` process marker, `ANDROC_SYSCALL_SHIM_DEBUG` diagnostics,
rebuilt as `libsyscall_shim.so` by `scripts/build-syscall-shim.sh` with the
minimal Linux UAPI headers under `include/linux/`.

It is a freestanding static AArch64 loader: seccomp-BPF traps path syscalls,
SIGSYS handles rootfs translation and binds in-process, and guest programs run
natively on the Android Linux kernel without ptrace, namespaces or a VM.
