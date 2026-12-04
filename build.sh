#!/bin/sh
# Build and test with nothing but a JDK — no Maven, no network.
#
#   ./build.sh              compile and run the checks
#   ./build.sh test         compile only

set -e
cd "$(dirname "$0")"

rm -rf out out-test
mkdir -p out out-test

find src/main/java -name '*.java' > /tmp/olog-java-main.txt
javac -d out @/tmp/olog-java-main.txt

find src/test/java -name '*.java' > /tmp/olog-java-test.txt
javac -cp out -d out-test @/tmp/olog-java-test.txt

if [ "$1" = "test" ]; then
  exit 0
fi

java -cp out:out-test dev.olog.VectorTest testdata
