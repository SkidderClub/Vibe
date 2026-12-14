#!/bin/sh
root=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
exec sh "$root/fabric/gradlew" -p "$root/fabric" "$@"
