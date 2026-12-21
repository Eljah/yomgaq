# UrmanRun — publication

- Java calculation on the complete YOMGAQ walk graph and static raster generation are reproducible in Maven. Historical railway scenarios, forest gradient, entrance trees and residential weights are retained.
- `Eljah/tizkererlekurman` retains the private Java tile generator and the complete `tile-data` validated image archive. It does not need Pages enabled.
- YOMGAQ's two generation workflows produce an Actions artifact; the archive workflow validates and writes it to `urmanrun-tiles-data`, then updates only the lightweight Pages frontend and `UrmanRun/tile-source.json` in `gh-pages`. The pointer pins an immutable public Git commit and metadata blob. Static PNG frames are fetched in spatial packages from raw.githubusercontent.com, decoded into PNG Blob URLs. No graph computation or bulk graph download is needed on the frontend.
- Existing vector view preserved at `UrmanRun/vector.html`; historical archive remains at `UrmanRun/legacy.html`.
- Public URL: https://eljah.github.io/yomgaq/UrmanRun/ . The 1 GiB Pages limit is avoided by storing static tile packages outside the Pages branch.

Every new public raster release also archives matching `UrmanRun/fresh` inputs and `UrmanRun/vendor` in the public data branch. Use its immutable release commit as `source_ref` in either project's manual tile generation workflow.
