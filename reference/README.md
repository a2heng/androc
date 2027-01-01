# Reference projects

Read-only git submodules for upstream reference. They are not linked into the
app, not imported by Gradle, and not part of our source tree.

```sh
git submodule update --init --depth 1 reference/opencode reference/miuix
```

| Path | Upstream | License | Why it is here |
|---|---|---|---|
| `opencode` | [anomalyco/opencode](https://github.com/anomalyco/opencode) | MIT | Official opencode runtime and API (pinned near `opencode.version`) |
| `miuix` | [compose-miuix-ui/miuix](https://github.com/compose-miuix-ui/miuix) | Apache-2.0 | Compose UI component and icon reference used by the app |

## License rule

Our own code is MIT (see `LICENSE`). Do not copy GPL source into `app/` or
`scripts/`; re-implement from documented behavior instead. Prebuilt binaries
and assets have their own licenses; see `THIRD_PARTY_LICENSES.md`.
