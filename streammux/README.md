# StreamMux on Nuvio Desktop

A fork of [NuvioDesktop](https://github.com/NuvioMedia/NuvioDesktop) (GPL-3.0) that opens, signs in to a
StreamMux account and plays. Sources, languages and catalogs are set up in the account.

- **Build (computers):** `./gradlew :composeApp:run -Pstreammux=true`; the installers are
  `packageReleaseMsi`, `packageReleaseDmg`, `packageReleaseDeb`, `packageReleaseRpm` and `packageReleaseAppImage`.
  Each one has to be built on its own system: the **StreamMux desktop** workflow does that on GitHub's machines.
- **Shared with the phone app:** everything outside `desktopMain`. Change it in streammux-mobile and merge it here.
- **Build (Android):** `./gradlew :androidApp:assembleStreammuxDebug`. For iOS build the App Store edition
  with `-Pstreammux=true`. `-PstreammuxApiUrl=…` and `-PstreammuxLinkUrl=…` point it at a test server.
- **Our code:** `composeApp/src/*/kotlin/stream/streammux/app`. Upstream files only call into it, one line
  each, behind `StreamMuxConfig.ENABLED`; `git grep -n -i streammux -- '*/com/nuvio/*'` lists every hook.
- **Texts and pictures:** `streammux.gradle` renames Nuvio on each build, then lays `composeResources/`
  on top. `brand.py` draws the pictures.
- **Version:** `desktop-version.txt` for computers and `version.txt` for phones, raised on every release. The updater asks streammux.stream for a newer one.
- **Follow upstream:** `git fetch upstream && git merge upstream/<branch>`, then build and run the tests.
