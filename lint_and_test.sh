#!/bin/sh
set -eux

MODE="${1:-}"
case "$MODE" in
"" | coverage) ;;
*)
	printf '%s\n' \
		"Usage: ./lint_and_test.sh [coverage]" \
		"" \
		"coverage  run all lint/test stages, then refresh checked-in coverage reports" >&2
	printf 'unknown mode: %s (expected "coverage" or no argument)\n' "$MODE" >&2
	exit 64
	;;
esac

detekt --config detekt.yaml --max-issues 0

if [ "$MODE" = "coverage" ]; then
	set -- -PenableAndroidTestCoverage=true clean
else
	set --
fi
set -- "$@" \
	:buildHealth \
	:common:test \
	:common:koverVerify \
	:app:testDebugUnitTest \
	:app:lintDebug \
	:app:assembleDebug \
	:app:emulatorSmokeTest
if [ "$MODE" = "coverage" ]; then
	set -- "$@" \
		koverHtmlReport \
		:app:createManagedDeviceDebugAndroidTestCoverageReport
fi
./gradlew "$@"

printf '\nAll verification stages passed.\n'
