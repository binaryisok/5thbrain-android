"""Print cold TTID statistics from AndroidX benchmark output."""
import json
import statistics
import sys
from pathlib import Path

for path in Path(sys.argv[1]).rglob("*benchmarkData.json"):
    for result in json.loads(path.read_text())["benchmarks"]:
        if result["className"].endswith(".ColdStart"):
            runs = sorted(result["metrics"]["timeToInitialDisplayMs"]["runs"])
            if len(runs) != 10:
                raise ValueError("Expected ten launches")
            print(f"Cold TTID median {statistics.median(runs):.1f} ms, p90 {runs[8]:.1f} ms")
            print("Sorted samples (ms)", runs)
            sys.exit(0)
sys.exit("Missing cold start measurements")
