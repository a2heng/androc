# contracts

The stable, compile-time contract shared by the Androc series.

Rules:

- No Android framework types, no third-party libraries.
- No behaviour, no process or file access: implementations live in the
  kernel, tools and UI modules.
- Additive changes only within a major version. Every product pins a
  contracts version.
