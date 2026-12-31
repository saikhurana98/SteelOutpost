#!/usr/bin/env bash
# Sourced by build.sh. Pin the compiler and libraries to the same wire schema.
: "${work:?caller must provide a build directory}"
deps="$PWD/build/deps"
mkdir -p "$deps"
fetch_dependency() {
    local file="$deps/${1##*/}"
    if [[ ! -e "$file" ]]; then
        curl -fsSL --retry 3 "https://repo.maven.apache.org/maven2/$1" -o "$file.part"
        mv "$file.part" "$file"
    fi
    echo "$2  $file" | shasum -a 256 -c -
}
case "$(uname -s)-$(uname -m)" in
  Darwin-arm64) os=osx-aarch_64; sum=bb621b25a3dd7a1d0f431196f9249143f3992eb51d47891d5aaf935f5b583096 ;;
  Darwin-x86_64) os=osx-x86_64; sum=1ee1360d9e6545854c54e2815123636da8fbe6bed2f009e6b0a0aea61ddc0b99 ;;
  Linux-x86_64) os=linux-x86_64; sum=e8d496f7dacade5bf42a11f4fbeb61e9bdfddd494fd292f5f1881ddc169e69cf ;;
  Linux-aarch64) os=linux-aarch_64; sum=f5b75fc64531cc68201a955c496ddc1079be73e9d2acf3b39f275ba01545862f ;;
  *) echo "Unsupported protoc platform" >&2; exit 1 ;;
esac
fetch_dependency "com/google/protobuf/protoc/4.33.5/protoc-4.33.5-$os.exe" "$sum"
fetch_dependency com/google/protobuf/protobuf-javalite/4.33.5/protobuf-javalite-4.33.5.jar ece36ddd43e05288257566417a6225fbda08b01ecdc81be1ff9627803c87b22f
fetch_dependency com/neovisionaries/nv-websocket-client/2.14/nv-websocket-client-2.14.jar eed0fb6f5ef5db17d087039f1e829cfe827363b2863265258a96f0ed323313b7
proto="$deps/protobuf-javalite-4.33.5.jar"
ws="$deps/nv-websocket-client-2.14.jar"
test -s "$proto" && test -s "$ws" || exit 1
compiler="$deps/protoc-4.33.5-$os.exe"
chmod +x "$compiler"
"$compiler" -I web/static --java_out="lite:$work/gen" web/static/relay.proto
