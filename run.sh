#!/bin/bash
# Compiles FundBridge and starts it. Then open http://localhost:8080 in a browser.
# Builds into out/ (not bin/, which VS Code uses) and targets Java 17, so it runs on any JDK 17 or newer.
cd "$(dirname "$0")"
mkdir -p out
javac --release 17 -encoding UTF-8 -d out src/*.java && java -cp out Main
