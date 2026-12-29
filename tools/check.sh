#!/bin/sh
set -eu
python3 tools/generate.py --check
python3 tools/v2.py --check
python3 -B -m unittest discover -s tools
./gradlew :app:spotlessCheck :app:compileDebugKotlin :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :benchmark:assembleBenchmark
