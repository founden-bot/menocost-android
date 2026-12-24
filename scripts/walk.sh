#!/bin/bash
# Installs the built app on the running emulator and walks through it: `flow` as a new user, `screens` with ten weeks of sample records.
set -eo pipefail
MODE=$1
mkdir -p shots out
adb install -r out/menocost-walk.apk
if [ "$MODE" = screens ]; then
  # The sample goes into the app's own folder, which only the emulator's root can write and which its first start makes.
  adb shell am start -W -n com.menocost.app/.MainActivity
  sleep 3
  adb root; adb wait-for-device; sleep 2
  adb shell am force-stop com.menocost.app
  adb shell pm grant com.menocost.app android.permission.POST_NOTIFICATIONS
  adb shell settings put global auto_time 0
  adb push app/src/test/resources/screens.json /data/local/tmp/records.json
  DIR=/data/user/0/com.menocost.app/files
  adb shell "mkdir -p $DIR && cp /data/local/tmp/records.json $DIR/records.json && chown \$(stat -c %u:%g $DIR/..) $DIR $DIR/records.json && restorecon -R $DIR"
  # The morning the sample was written for.
  adb shell date 122409412026.00
fi
python3 -u scripts/walk.py shots "$MODE" 2>&1 | tee "out/walk-$MODE.log"
