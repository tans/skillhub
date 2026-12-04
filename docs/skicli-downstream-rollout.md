# skicli downstream rollout

The default employee client is `npm i -g skicli` from https://github.com/tans/skicli. Its registry is https://skillhub.minapp.xin, with `SKICLI_REGISTRY`, `SKICLI_TOKEN`, `~/.skicli/` and per-skill `.skicli/metadata.json`. Keep REST routes, SkillHub branding, upstream cli/ source and ClawHub compatibility unchanged.

The anonymous /registry/skill.md guide and reviewed helper source now use version 2.0.3. The runtime manifest previously pointed to the immutable upstream 2.0.2 ZIP. That entry is removed rather than silently reusing an old ZIP/checksum. Existing deployments may still have 2.0.2 in the database; the new guide explicitly requests 2.0.3 and skips persistent helper setup if not yet published. It does not remove existing skills or credentials.

Before fully enabling persistent helper setup:
1. Build the reviewed packages: `python3 scripts/build-builtin-skills.py --output /tmp/skillhub-builtin`.
2. Upload skillhub-cli-2.0.3.zip to the approved artifact host and add the actual HTTPS URL and SHA-256 from artifacts.json to the runtime manifest (or publish the reviewed package through SkillHub).
3. Deploy and verify /registry/skill.md, the helper version, and a clean-machine skicli install. Existing helper installations need explicit migration; do not overwrite unrelated local files.

CI should verify frontend copy/link tests, template/builtin equality and package reproducibility. No npm publication or deployment is part of this PR.


State-directory follow-up: release the corresponding skicli change (tans/skicli#2) before rolling out this documentation as the new default. Older packages still use `.skillcli`; do not automatically move old state. The new guide explicitly documents both layouts.
