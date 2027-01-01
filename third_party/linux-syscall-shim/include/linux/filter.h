#ifndef _LINUX_FILTER_H
#define _LINUX_FILTER_H
#include <stdint.h>
struct sock_filter { uint16_t code; uint8_t jt; uint8_t jf; uint32_t k; };
struct sock_fprog { unsigned short len; struct sock_filter *filter; };
#define BPF_LD   0x00
#define BPF_W    0x00
#define BPF_ABS  0x20
#define BPF_JMP  0x05
#define BPF_JEQ  0x10
#define BPF_JGT  0x20
#define BPF_JGE  0x30
#define BPF_JA   0x00
#define BPF_K    0x00
#define BPF_RET  0x06
#define BPF_STMT(code, k) { (uint16_t)(code), 0, 0, k }
#define BPF_JUMP(code, k, jt, jf) { (uint16_t)(code), jt, jf, k }
#endif
#ifndef BPF_ALU
#define BPF_ALU 0x04
#define BPF_AND 0x50
#define BPF_OR  0x40
#endif
