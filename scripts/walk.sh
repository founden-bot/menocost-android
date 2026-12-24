#!/bin/bash
# Installs the built app on the running emulator and walks through it: first as a new user, then with ten weeks of sample records.
set -eo pipefail
mkdir -p shots
adb install -r out/menocost-walk.apk
python3 -u scripts/walk.py shots flow 2>&1 | tee out/walk.log
# The sample goes into the app's own folder, which only the emulator's root can write.
adb root; adb wait-for-device; sleep 2
adb shell am force-stop com.menocost.app
adb shell settings put global auto_time 0
adb push app/src/test/resources/screens.json /data/local/tmp/records.json
DIR=/data/user/0/com.menocost.app/files
adb shell "cp /data/local/tmp/records.json $DIR/records.json && chown \$(stat -c %u:%g $DIR) $DIR/records.json && restorecon $DIR/records.json"
# The morning the sample was written for.
adb shell date 122409412026.00
python3 -u scripts/walk.py shots screens 2>&1 | tee -a out/walk.log
