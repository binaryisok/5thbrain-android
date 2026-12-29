#!/bin/sh
set -eu
python3 -B -m unittest discover -s tools
./gradlew spotlessCheck compileDebugKotlin testDebugUnitTest lintDebug assembleDebug
