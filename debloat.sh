#!/data/data/com.termux/files/usr/bin/bash
# Removes NVIDIA/Google extras from the Shield for user 0 (reversible, no root).
# Undo one app:  adb -s localhost:5555 shell cmd package install-existing <package>
# Kept on purpose: com.nvidia.ota (system updates) and the favourite streaming apps.

adb connect localhost:5555 >/dev/null

for p in \
  com.nvidia.stats \
  com.nvidia.diagtools \
  com.nvidia.feedback \
  com.nvidia.tegrazone3 \
  com.nvidia.nvgamecast \
  com.google.android.feedback \
  com.google.android.play.games \
  com.google.android.videos \
  com.google.android.youtube.tvmusic \
  com.android.printspooler
do
  printf '%-40s ' "$p"
  adb -s localhost:5555 shell pm uninstall -k --user 0 "$p"
done
