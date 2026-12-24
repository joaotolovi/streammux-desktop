#!/bin/bash
# mac.sh RUNTIME_DIRECTORY (on a Mac): upstream's player for macOS carries FFmpeg 7.0.1, which runs to the
# end of a film opened in its middle. Builds that version's libavformat with mov-seek.patch and puts it in
# place of the bundled one; the rest of the player stays as it came.
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd); runtime=$(cd "$1" && pwd); library=libavformat.61.dylib
work=$(mktemp -d); cd "$work"

curl -fsSL --retry 3 -o ffmpeg.tar.xz https://ffmpeg.org/releases/ffmpeg-7.0.1.tar.xz
echo "bce9eeb0f17ef8982390b1f37711a61b4290dc8c2a0c1a37b5857e85bfb0e4ff  ffmpeg.tar.xz" | shasum -a 256 -c
tar xf ffmpeg.tar.xz; cd ffmpeg-7.0.1; patch -p1 < "$here/mov-seek.patch"

# Headers from Homebrew and the system, libraries from the player itself.
brew list gnutls >/dev/null 2>&1 || HOMEBREW_NO_AUTO_UPDATE=1 brew install -q gnutls
command -v pkg-config >/dev/null || HOMEBREW_NO_AUTO_UPDATE=1 brew install -q pkgconf
mkdir "$work/pc"
printf 'Name: gnutls\nDescription: x\nVersion: 3.8.0\nCflags: -I%s/include -I%s/include\nLibs: %s\n' \
  "$(brew --prefix gnutls)" "$(brew --prefix)" "$runtime/libgnutls.30.dylib" > "$work/pc/gnutls.pc"
printf 'Name: libxml-2.0\nDescription: x\nVersion: 2.9.0\nCflags: -I%s/usr/include/libxml2\nLibs: -lxml2\n' \
  "$(xcrun --show-sdk-path)" > "$work/pc/libxml-2.0.pc"
export PKG_CONFIG_LIBDIR="$work/pc"
[ "$(uname -m)" = arm64 ] && export MACOSX_DEPLOYMENT_TARGET=12.0 || export MACOSX_DEPLOYMENT_TARGET=10.15

# The decoders stay on: this library has code of its own for H.264 that is left out without them.
./configure --enable-shared --disable-static --disable-programs --disable-doc --disable-x86asm \
  --enable-gpl --enable-version3 --enable-gnutls --enable-libxml2 --disable-securetransport \
  --disable-encoders --disable-filters --disable-hwaccels --disable-devices \
  --disable-xlib --disable-libxcb --disable-sdl2 --install-name-dir=@rpath > configure.log || { tail -20 ffbuild/config.log; exit 1; }
make -j"$(sysctl -n hw.ncpu)" "libavformat/$library" > make.log 2>&1 || { grep -m9 -i error make.log; exit 1; }

# Everything the player asks of this library has to be there.
exported() { nm -gU "$1" | awk '{print $NF}' | sort -u; }
missing=$(comm -23 <(exported "$runtime/$library") <(exported "libavformat/$library"))
[ -z "$missing" ] || { echo "missing: $missing"; exit 1; }
otool -L "libavformat/$library"
strip -x "libavformat/$library"; codesign --force --sign - "libavformat/$library"
cp "libavformat/$library" "$runtime/$library"
rm -rf "$work"
