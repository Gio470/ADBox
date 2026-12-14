# Notices

ADBox 2 is a modified version of [FinaSU](https://github.com/LyraVoid/FinaSU), combined with the tools of ADBox 1.0. As a whole it is
licensed under the GNU General Public License, version 3 ([LICENSE](LICENSE)). Anyone who shares the app has to share this source code with
it, under the same license.

## What was changed

Modified on 2026-12-12, starting from the Android manager in FinaSU commit `caf6a41`:

- The root features are gone: module, superuser, policy, kernel and boot image pages, and everything that talks to a kernel.
- The package was renamed from `me.weishu.kernelsu` to `dev.adbox.fina`.
- The home page, the tabs, the tool pages and the texts are ADBox's.
- Authentication, wallpapers, music and sounds, the profile, and theme files were left out.
- The Material skin, the translations, the theme store, the bundled font, sounds and pictures, and the online avatars were left out.
- The app has no internet permission.

## What it contains

| Part | License | Source |
| --- | --- | --- |
| FinaSU, in `dev/adbox/fina` | GPL-3.0 | https://github.com/LyraVoid/FinaSU |
| KernelSU manager, which FinaSU is based on | GPL-3.0 | https://github.com/tiann/KernelSU |
| ADBox 1.0, in `dev/adbox/toolkit` | Apache-2.0 ([text](app/src/main/assets/licenses/Apache-2.0.txt)) | |
| COUI-Kit | [MPL-2.0](https://www.mozilla.org/MPL/2.0/) | https://github.com/ItosEO/COUI-Kit |
| AndroidX and Jetpack Compose | Apache-2.0 | https://github.com/androidx/androidx |
| Kotlin, coroutines and serialization | Apache-2.0 | https://github.com/JetBrains/kotlin |
| MaterialKolor | MIT, with Apache-2.0 parts | https://github.com/jordond/MaterialKolor |
| Colormath | MIT | https://github.com/ajalt/colormath |
| Liquid | Apache-2.0 | https://github.com/FletchMcKee/liquid |
| Poko annotations | Apache-2.0 | https://github.com/drewhamilton/Poko |
| XZ for Java | 0BSD | https://github.com/tukaani-project/xz-java |

The license texts are in `app/src/main/assets/licenses`, and the app shows them under Settings, Open source licenses.
