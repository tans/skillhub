#!/usr/bin/env bash
set -Eeuo pipefail

exec 9>/run/lock/skillhub-web-deploy.lock
if ! flock -n 9; then
  echo "Another SkillHub web deployment is active; skipping this run."
  exit 0
fi

repo_root=$(git rev-parse --show-toplevel)
production_dir=${SKILLHUB_MINAPP_DIR:-/data/skillhub}
image_tag=skillhub-minapp-web:production
compose=(docker compose -p skillhub --env-file .env.release -f compose.release.yml -f compose.host.yml -f compose.server.yml -f compose.web.yml)
env_backup=
container_changed=0

restore_on_error() {
  result=$?
  if (( result != 0 )) && [[ -n $env_backup ]]; then
    cp "$env_backup" "$production_dir/.env.release"
    if (( container_changed )); then
      "${compose[@]}" up -d --no-deps web || true
    fi
  fi
  return "$result"
}
trap restore_on_error EXIT

cd "$repo_root"
[[ $(git branch --show-current) == DEV ]] || { echo "Deploy from DEV only." >&2; exit 1; }
[[ -z $(git status --porcelain --untracked-files=no) ]] || { echo "Commit or remove source changes before deployment." >&2; exit 1; }

git fetch origin DEV
git merge --ff-only origin/DEV
release_sha=$(git rev-parse HEAD)

deployed_sha=$(python3 - "$production_dir/deployment.json" <<'PY'
import json
import sys
from pathlib import Path

print(json.loads(Path(sys.argv[1]).read_text())["web_release"]["source_revision"])
PY
)
if git merge-base --is-ancestor "$deployed_sha" "$release_sha" \
  && git diff --quiet "$deployed_sha" "$release_sha" -- web/ deploy/minapp/Dockerfile.web \
  && docker inspect skillhub-web-1 --format '{{.Config.Image}} {{.State.Health.Status}}' 2>/dev/null \
    | grep -Fxq 'skillhub-minapp-web:production healthy'; then
  echo "No Web source changes since deployed revision $deployed_sha."
  exit 0
fi

cd "$production_dir"
[[ -f .env.release && -f compose.web.yml && -f deployment.json ]] || { echo "Production configuration is incomplete." >&2; exit 1; }
env_backup=$(mktemp)
cp .env.release "$env_backup"

npx --yes pnpm@10.33.0 --dir "$repo_root/web" install --frozen-lockfile
VITE_SITE_PRESENTATION_ENABLED=false npx --yes pnpm@10.33.0 --dir "$repo_root/web" build

docker build -f "$repo_root/deploy/minapp/Dockerfile.web" \
  --build-arg "SOURCE_REVISION=$release_sha" \
  -t "$image_tag" "$repo_root"
new_image_id=$(docker image inspect "$image_tag" --format '{{.Id}}')

python3 - "$production_dir/.env.release" "$image_tag" <<'PY'
from pathlib import Path
import sys

path = Path(sys.argv[1])
lines = path.read_text().splitlines()
key = "SKILLHUB_MINAPP_WEB_IMAGE="
matches = [index for index, line in enumerate(lines) if line.startswith(key)]
if len(matches) != 1:
    raise SystemExit("Expected one SKILLHUB_MINAPP_WEB_IMAGE setting")
lines[matches[0]] = key + sys.argv[2]
path.write_text("\n".join(lines) + "\n")
PY

"${compose[@]}" config --quiet
"${compose[@]}" up -d --no-deps web
container_changed=1

for attempt in $(seq 1 60); do
  health=$(docker inspect skillhub-web-1 --format '{{.State.Health.Status}}' 2>/dev/null || true)
  [[ $health == healthy ]] && break
  [[ $health == unhealthy ]] && { docker logs --tail=80 skillhub-web-1 >&2; exit 1; }
  sleep 2
done
[[ ${health:-} == healthy ]] || { docker logs --tail=80 skillhub-web-1 >&2; exit 1; }

for url in https://skillhub.minapp.xin/ https://jie-skills.minapp.xin/; do
  curl --fail --silent --show-error "$url" --output /dev/null
done
curl --fail --silent --show-error 'https://skillhub.minapp.xin/api/v1/skills?limit=1' --output /dev/null
curl --fail --silent --show-error 'https://skillhub.minapp.xin/registry/skill.md' \
  | cmp - "$repo_root/web/dist/registry/skill.md" \
  || { echo "Live registry guide does not match the built guide." >&2; exit 1; }

guide_bundle=$(grep -lF 'https://iflytek.github.io/skillhub/guide/cli.html' "$repo_root"/web/dist/assets/router-*.js | head -n 1)
[[ -n $guide_bundle ]] || { echo "Built homepage does not contain the CLI guide link." >&2; exit 1; }
namespace_bundle=$(grep -lF 'market-namespace' "$repo_root"/web/dist/assets/search-*.js | head -n 1)
[[ -n $namespace_bundle ]] || { echo "Built market search is missing the joined-namespace filter." >&2; exit 1; }
publish_route_bundle=$(grep -lF 'publish-guide' "$repo_root"/web/dist/assets/router-*.js | head -n 1)
[[ -n $publish_route_bundle ]] || { echo "Built app is missing the public publishing guide route." >&2; exit 1; }
publish_prompt_bundle=$(grep -lF 'api/v1/tokens/default' "$repo_root"/web/dist/assets/*.js | head -n 1)
[[ -n $publish_prompt_bundle ]] || { echo "Built app is missing the personal publishing token flow." >&2; exit 1; }
guide_asset=${guide_bundle##*/}
namespace_asset=${namespace_bundle##*/}
publish_prompt_asset=${publish_prompt_bundle##*/}
live_bundle=$(curl --fail --silent --show-error "https://skillhub.minapp.xin/assets/$guide_asset")
printf '%s' "$live_bundle" | grep -F 'https://iflytek.github.io/skillhub/guide/cli.html' >/dev/null
printf '%s' "$live_bundle" | grep -F 'publish-guide' >/dev/null \
  || { echo "Live app bundle is missing the public publishing guide route." >&2; exit 1; }
curl --fail --silent --show-error "https://skillhub.minapp.xin/assets/$namespace_asset" \
  | grep -F 'market-namespace' >/dev/null \
  || { echo "Live market bundle is missing the joined-namespace filter." >&2; exit 1; }
curl --fail --silent --show-error "https://skillhub.minapp.xin/publish-guide" --output /dev/null
curl --fail --silent --show-error "https://skillhub.minapp.xin/assets/$publish_prompt_asset" \
  | grep -F 'api/v1/tokens/default' >/dev/null \
  || { echo "Live publishing guide bundle is missing its personal token flow." >&2; exit 1; }

python3 - "$repo_root/deploy/minapp/production.json" "$production_dir/deployment.json" "$release_sha" "$image_tag" "$new_image_id" <<'PY'
import json
from datetime import datetime, timezone
from pathlib import Path
import sys

source_path, runtime_path, revision, image, image_id = map(Path, sys.argv[1:])
runtime = json.loads(runtime_path.read_text())
record = {
    "public_urls": ["https://skillhub.minapp.xin", "https://jie-skills.minapp.xin"],
    "web": {
        "source_revision": str(revision),
        "image": str(image),
        "image_id": str(image_id),
        "verified_at": datetime.now(timezone.utc).isoformat(timespec="seconds"),
    },
    "server_image": runtime["server_release"]["image"],
    "database_and_storage": "existing persistent production volumes",
}
source_path.write_text(json.dumps(record, ensure_ascii=False, indent=2) + "\n")
runtime["web_release"] = record["web"]
runtime_path.write_text(json.dumps(runtime, ensure_ascii=False, indent=2) + "\n")
PY

git -C "$repo_root" add deploy/minapp/production.json
git -C "$repo_root" commit -m "deploy: record SkillHub web release $release_sha"
git -C "$repo_root" push origin DEV

while IFS= read -r existing_image; do
  [[ -z $existing_image || $existing_image == "$image_tag" ]] || docker image rm "$existing_image"
done < <(docker image ls --format '{{.Repository}}:{{.Tag}}' skillhub-minapp-web)

docker inspect skillhub-web-1 --format 'web={{.Config.Image}} image_id={{.Image}} health={{.State.Health.Status}}'
echo "Deployed source revision $release_sha"
rm -f "$env_backup"
env_backup=
trap - EXIT
