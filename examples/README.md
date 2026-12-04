# Example streams

Copied from the `examples/` directory of
[das2C](https://github.com/das-developers/das2C), which is the reference
implementation for das2 and das3 streams.  They are kept here, rather than
read from a das2C checkout, so that this repository records exactly which
inputs das2java was tested against regardless of what das2C does later.

| Source   |                                                        |
|----------|--------------------------------------------------------|
| Commit   | `1d34d2874d88ce9673e5fa12395ce0a84f70be75` (2026-11-30) |
| Copied   | 2026-12-02                                             |

Every file is byte-identical to the blob at that commit.  Do not edit them
here: packet headers carry byte counts, and the `.info` and `.csv` files are
compared byte for byte.  To pick up a das2C change, re-copy and update the
commit above.

## What is here

"Working" follows das2C's own definition: the streams its `make test` reads
as regression fixtures (`V2_FIXTURES` and `V3_FIXTURES` in
`buildfiles/Linux.mak`).

| Extension      | Count | Contents                                        |
|----------------|-------|-------------------------------------------------|
| `.d2s`, `.d2t` | 6, 13 | das2.2 streams, binary and text                 |
| `.d3b`, `.d3t` | 23, 29| das3 streams, binary and text                   |
| `.info`        | 7     | das2C `das3_info` output for the same-named stream |
| `.csv`         | 4     | das2C `das3_csv` output for the same-named stream  |

The `.info` and `.csv` files are das2C's expected output and serve as an
independent statement of what a stream contains.

## What was left out

| File                               | Why                                          |
|------------------------------------|----------------------------------------------|
| `ex28_epop_fai_mgf_img.d3b`, `.d3t` | Held by das2C: still in a retired dialect, excluded from its own fixtures |
| `ex16_mag_grid_doc.d3x`            | A das3 document, not a stream                |
| `ex01_polar_mfe`, `ex02_galileo_sys3` `.bin` and `.dsdf` | das1 reader inputs       |
| `ex09_waves_survey_varmap.conf`, `ex11_juno_fgm_scse.toml` | Inputs to das2C conversion tools |
| `ex12_sounder_xyz.cdf`             | CDF export gold                              |

das2C also keeps small fixtures under `test/streams/`, among them streams
that are invalid by design (`reject_*`) or not yet supported (`notimp_*`).
None of those are copied here.
