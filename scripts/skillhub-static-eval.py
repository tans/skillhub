#!/usr/bin/env python3
"""Read or report one SkillHub static Eval run from the Multica runner."""
import argparse
import hashlib
import hmac
import json
import os
import sys
import urllib.error
import urllib.request
from urllib.parse import urlsplit
from uuid import UUID


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("action", choices=("input", "report"))
    parser.add_argument("skill_id", type=int)
    parser.add_argument("version_id", type=int)
    parser.add_argument("event_id", type=UUID)
    args = parser.parse_args()
    secret = os.environ.get("SKILLHUB_SKILL_EVAL_HOOK_SIGNING_SECRET")
    origin = os.environ.get("SKILLHUB_EVAL_ORIGIN", "")
    url = urlsplit(origin)
    if not secret or url.scheme != "https" or not url.hostname or url.username or url.password or url.path or url.query or url.fragment:
        parser.error("Configure the runner signing secret and HTTPS SkillHub origin")
    if args.skill_id < 1 or args.version_id < 1:
        parser.error("Skill and version IDs must be positive")

    path = f"/api/v1/skill-evals/{args.skill_id}/{args.version_id}/runs/{args.event_id}"
    headers = {}
    if args.action == "input":
        method = "GET"
        path += "/input"
        body = None
        signed = f"GET {path}".encode()
    else:
        method = "PUT"
        body = sys.stdin.buffer.read(32769)
        if len(body) > 32768:
            parser.error("Static Eval report must fit within 32 KiB")
        headers["Content-Type"] = "application/json"
        signed = body

    headers["X-SkillHub-Signature"] = "sha256=" + hmac.new(secret.encode(), signed, hashlib.sha256).hexdigest()
    request = urllib.request.Request(origin + path, data=body, headers=headers, method=method)
    try:
        with urllib.request.build_opener(NoRedirect()).open(request, timeout=20) as response:
            if args.action == "input":
                sys.stdout.write(response.read(65536).decode("utf-8", errors="replace"))
            else:
                result = json.load(response)
                if result.get("code") != 0:
                    sys.exit("SkillHub rejected the Eval update")
                print("Eval update accepted")
    except urllib.error.HTTPError as error:
        sys.exit(f"SkillHub returned HTTP {error.code}")
    except urllib.error.URLError:
        sys.exit("Unable to reach SkillHub")


if __name__ == "__main__":
    main()
