#!/usr/bin/env bash
# Export our flat SVG paths to Android's 108 dp adaptive icon layers.
set -euo pipefail
cd "$(dirname "$0")/.."

# The artwork uses one path per line, with literal fill colours and absolute view boxes.
vector() {
    local mode=$1
    shift
    awk -F '"' -v mode="$mode" '
    BEGIN {
        print "<?xml version=\"1.0\" encoding=\"utf-8\"?>"
        print "<!-- Generated from artwork/ by scripts/build-icons.sh -->"
        print "<vector xmlns:android=\"http://schemas.android.com/apk/res/android\""
        print "    android:width=\"108dp\" android:height=\"108dp\""
        print "    android:viewportWidth=\"1080\" android:viewportHeight=\"1080\">"
    }
    /<path / {
        if ($1 !~ /<path fill=$/ || $3 != " d=" || NF != 5) exit 1
        if (mode == "mono") {
            # One compound path cuts out the eyes and sticker for the wallpaper tint.
            contours = contours $4
        } else {
            printf "    <path android:fillColor=\"%s\" android:pathData=\"%s\"/>\n", $2, $4
        }
        count++
    }
    END {
        if (!count) exit 1
        if (mode == "mono")
            printf "    <path android:fillColor=\"#FFFFFF\" android:fillType=\"evenOdd\" android:pathData=\"%s\"/>\n", contours
        print "</vector>"
    }' "$@"
}

host=app/src/main/res/drawable
hi=sample/src/main/res/drawable
vector colour artwork/reveal-cat.svg > "$host/reveal_logo.xml"
vector colour artwork/reveal-cat.svg artwork/hi.svg > "$hi/hi_icon.xml"
vector mono artwork/themed.svg > "$host/reveal_themed.xml"
vector mono artwork/themed.svg artwork/hi.svg > "$hi/hi_themed.xml"
