#!/usr/bin/env bash
# Installa Ye Player sul telefono collegato via USB e lo avvia.
# Uso: ./install.sh            -> build release (ottimizzata, fluida)
#      ./install.sh debug      -> build di debug
set -euo pipefail
cd "$(dirname "$(readlink -f "$0")")"
variant="${1:-release}"
if [ "$variant" = "debug" ]; then pkg=com.yeplayer.app.debug; else pkg=com.yeplayer.app; fi
adb install -r app/build/outputs/apk/"$variant"/*.apk
adb shell monkey -p "$pkg" -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1
