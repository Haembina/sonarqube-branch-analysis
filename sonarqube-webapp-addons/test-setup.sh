#!/usr/bin/env bash

set -Eeuo pipefail

addons_root=$(CDPATH='' cd -- "$(dirname "$0")" && pwd)
test_root=$(mktemp -d)
trap 'rm -rf "${test_root}"' EXIT HUP INT TERM

webapp="${test_root}/webapp"
addons="${test_root}/addons"
said="${test_root}/said"
original="export const baseViteConfig = { build: {} };"
mkdir -p "${webapp}/libs/sq-server-addons" "${webapp}/.nx/workspace-data" "${webapp}/.nx/cache" "${addons}/src"
touch "${webapp}/libs/sq-server-addons/stub.ts" "${webapp}/.nx/workspace-data/project-graph.json" "${webapp}/.nx/cache/kept"
printf '%s\n' "${original}" > "${webapp}/vite.config.base.ts"
printf '%s\n' "export const page = 'first';" > "${addons}/src/index.ts"
printf '%s\n' "version=1.2.3" > "${test_root}/gradle.properties"
unset PLUGIN_VERSION

bash "${addons_root}/setup.sh" "${webapp}" "${addons}" > "${said}"
grep -Fxq 'Copying the addons into sonarqube-webapp/libs/sq-server-addons' "${said}"
grep -Fxq 'Overriding config vite.config.base.ts' "${said}"
grep -Fq "BRANCH_ANALYSIS_RELEASE: JSON.stringify('1.2.3')," "${webapp}/vite.config.base.ts"

test ! -L "${webapp}/libs/sq-server-addons"
grep -Fq "'first'" "${webapp}/libs/sq-server-addons/src/index.ts"
test ! -e "${webapp}/libs/sq-server-addons/stub.ts"
test ! -e "${webapp}/.nx/workspace-data"
test -e "${webapp}/.nx/cache/kept"
test "$(cat "${webapp}/vite.config.src.ts")" = "${original}"
grep -Fq "from './vite.config.src'" "${webapp}/vite.config.base.ts"
grep -Fq "outDir: process.env.BUILD_OUTPUT_DIR || 'build/webapp'," "${webapp}/vite.config.base.ts"

printf '%s\n' "export const page = 'second';" > "${addons}/src/index.ts"
bash "${addons_root}/setup.sh" "${webapp}" "${addons}" > "${said}"

grep -Fxq 'vite.config.base.ts already wraps vite.config.src.ts, rewriting the wrapper' "${said}"
grep -Fq "'second'" "${webapp}/libs/sq-server-addons/src/index.ts"
test "$(cat "${webapp}/vite.config.src.ts")" = "${original}"
grep -Fq "from './vite.config.src'" "${webapp}/vite.config.base.ts"

updated="export const baseViteConfig = { build: { sourcemap: true } };"
printf '%s\n' "${updated}" > "${webapp}/vite.config.base.ts"
bash "${addons_root}/setup.sh" "${webapp}" "${addons}" > /dev/null

test "$(cat "${webapp}/vite.config.src.ts")" = "${updated}"
grep -Fq "from './vite.config.src'" "${webapp}/vite.config.base.ts"

PLUGIN_VERSION=4.5.6 bash "${addons_root}/setup.sh" "${webapp}" "${addons}" > /dev/null
grep -Fq "BRANCH_ANALYSIS_RELEASE: JSON.stringify('4.5.6')," "${webapp}/vite.config.base.ts"

mkdir -p "${addons}/patches" "${webapp}/apps"
printf '%s\n' "const slot = 'none';" > "${webapp}/apps/card.ts"
cat > "${addons}/patches/card.patch" <<'PATCH'
--- a/apps/card.ts
+++ b/apps/card.ts
@@ -1 +1 @@
-const slot = 'none';
+const slot = 'addon';
PATCH
bash "${addons_root}/setup.sh" "${webapp}" "${addons}" > /dev/null
grep -Fq "'addon'" "${webapp}/apps/card.ts"

bash "${addons_root}/setup.sh" "${webapp}" "${addons}" > /dev/null
grep -Fq "'addon'" "${webapp}/apps/card.ts"

printf '%s\n' "const slot = 'moved upstream';" > "${webapp}/apps/card.ts"
if bash "${addons_root}/setup.sh" "${webapp}" "${addons}" > /dev/null 2>&1; then
  echo "setup.sh went on with a patch the webapp no longer takes" >&2
  exit 1
fi
rm -r "${addons}/patches"

rm "${test_root}/gradle.properties"
if bash "${addons_root}/setup.sh" "${webapp}" "${addons}" > /dev/null 2>&1; then
  echo "setup.sh copied the addons with no release version to name" >&2
  exit 1
fi
