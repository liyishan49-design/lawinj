# Third-party licenses

LawinJ's own code is under GNU AGPL-3.0 (`LICENSE`). Everything below keeps its own license. This file is the list to read before you publish or ship a build. The jar-by-jar inventory is `tools/sbom.json`. The Chinese notice for the same components is `licenses/第三方组件与许可证声明.md`.

## Compatible with an AGPL-3.0 distribution

These can sit inside or beside an AGPL-3.0 release if you keep their copyright and license notices.

| Component | License | What to keep |
|---|---|---|
| RuoYi-Vue 3.9.2 | MIT | `ruoyi/LICENSE`. LawinJ may be distributed under AGPL-3.0; the RuoYi portions also remain available under MIT. |
| Backend jars marked Apache-2.0, MIT, BSD, EDL-1.0, or ISC in `tools/sbom.json` | Permissive | Notices. Apache-2.0 also needs its NOTICE text where the jar ships one. |
| Vue 2, Element UI, and the other frontend packages in `ruoyi-ui/package.json` | MIT, BSD-3-Clause, or Apache-2.0 | Notices. No copyleft frontend dependency was identified from the declared package licenses. |
| Redis 5.0.14 | BSD-3-Clause | The BSD notice. |
| OpenJDK 17 (Temurin), when bundled | GPL-2.0 + Classpath Exception | The exception allows running LawinJ on this JDK and shipping the runtime beside the app. |
| logback 1.5.38 | EPL-1.0 or LGPL-2.1 (dual) | Distribute the unmodified jars under the LGPL-2.1 option and keep the notice. |
| JNA 5.19.1, jsqlparser 4.7 | LGPL-2.1 | Unmodified jars on the classpath. Users must be able to replace those jars. Do not copy their source into AGPL files. |
| aspectjweaver 1.9.25.1, jakarta.annotation-api 3.0.0, jakarta.servlet-api 6.1.0 | EPL-2.0 | Unmodified separate jars. EPL-2.0 is a weak copyleft and is a poor fit for copying source into an AGPL file. Classpath use of the unmodified binaries is how this tree uses them. |
| MySQL Connector/J 9.7.0 | GPL-2.0 + Universal FOSS Exception v1.0 | The exception allows linking this driver with AGPL-3.0 code. Keep the GPL notice and the exception. `tools/sbom.json` used to label this jar "SSPL/RSAL"; that label was wrong. The license string on the jar is the FOSS exception, and the SBOM family field has been corrected. |

## Needs care: not an AGPL relicensing

These are fine only as separate programs or under their own terms. Do not describe them as AGPL, and do not merge their source into the LawinJ tree.

| Component | License | Flag |
|---|---|---|
| MySQL Community Server 8.0.40 | GPL-2.0-only | GPL-2.0-only and AGPL-3.0 cannot be combined into one relicensed work. Shipping the unmodified official server as its own process, with `licenses/COPYING-GPL-2.0.txt` and a source offer (https://dev.mysql.com/downloads/mysql/ , version 8.0.40), is aggregation: LawinJ talks to it over SQL. Users who do not want GPL can run their own MySQL and point LawinJ at it. |
| Microsoft Edge WebView2 runtime and the WebView2 SDK | Microsoft proprietary terms | The Windows shell (`client/Client.cs`) is LawinJ code under AGPL-3.0. The WebView2 binaries are not. Ship them only under Microsoft's redistributable terms, or rely on the runtime already installed with Windows. |
| Redis 7.4 and later | RSALv2 or SSPL | Not in this tree. Redis 5.0.14 is BSD. Do not upgrade the bundled Redis to 7.4+ without a new license review. SSPL and RSALv2 are not compatible with an AGPL-3.0 distribution. |

No component in the current SBOM is under SSPL, RSALv2, or a non-commercial license, after the Connector/J label correction above.

## Frontend npm tree

`npm install` in `ruoyi-ui` (Node 22) was scanned by reading each package's `license` field. The counts were overwhelmingly MIT, ISC, BSD, and Apache-2.0.

Two names need a choice, and both are build tools rather than code shipped inside the law-firm pages:

| Package | License | How this release uses it |
|---|---|---|
| node-forge | BSD-3-Clause OR GPL-2.0 | Dual license. This distribution elects BSD-3-Clause. |
| webpack-chain | MPL-2.0 | Vue CLI's build helper. MPL-2.0 is file-level. It is not copied into LawinJ source, and it is not part of the pages served to users. |
| caniuse-lite | CC-BY-4.0 | Browser-compatibility data used at build time. |

Direct dependencies in `ruoyi-ui/package.json` (Vue, Element UI, axios, echarts, and the rest) are MIT, BSD, or Apache-2.0.

## What was checked

- `tools/sbom.json` backend jars and the runtime section.
- `ruoyi/LICENSE` (MIT) and `licenses/COPYING-GPL-2.0.txt`.
- `ruoyi-ui/node_modules/*/package.json` license fields after `npm install`. Re-scan if you add packages.
