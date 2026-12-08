# Upstream integration, 2026-12-05

The official SCIM migration keeps its original `V130__directory_connection_scim_users.sql` name and bytes. Official migrations live in `db/migration`. Jai keeps idempotent downstream SQL in `db/jai-migration` using `R__jai_<sequence>_<description>.sql`. The application configures Flyway to load both directories. Flyway runs these repeatable migrations after versioned migrations. The number in a Jai script's description controls its ordering among Jai repeatables and stays outside Flyway's version sequence. Keep existing table data safe if a repeatable is applied again.

Jai Eval uses `R__jai_0001_skill_eval.sql`. It creates the private Eval tables and indexes when absent. The production Flyway history was checked read-only on 2026-12-07. The latest applied official migration was V129, with no V130 or V130.1 entry and neither Eval table present. Use the normal V129 upgrade path after backup and staging verification.

An environment that ran the intermediate downstream `V130__skill_eval.sql` has a different history at version 130. Flyway validation should stop on that history. Restore its backup in an isolated environment and reconcile migration history under a separate reviewed procedure before any cutover. Preserve the Eval tables and data. Keep production history untouched during verification.

Continue to verify the restored database and application in staging with an approved production backup before upgrading production. The native skicli documentation retains downstream command contracts. Port and verify official CLI fixes in tans/skicli before changing those docs.

Downstream Web features must also be checked after every upstream merge. The marketplace namespace filter from `de27ff50` is retained in `web/src/pages/search.tsx` and `web/src/features/search/market-search-controls.tsx`; it is included in the merged tree. See [downstream customization register](../../docs/downstream-customizations.md) for its behavior and deployment safeguards.
