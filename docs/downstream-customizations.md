# Downstream customizations

This file tracks product behavior added or adapted in `tans/skillhub` so upstream synchronization and production deployment can preserve it deliberately.

## Marketplace namespace filter

Commit `de27ff50` added a namespace selector to marketplace search. Authenticated users load the namespaces available to their account through `GET /api/web/me/namespaces`; the selector filters results by the chosen namespace while retaining other search filters. Anonymous users do not see this selector. The control is implemented in `web/src/pages/search.tsx` and `web/src/features/search/market-search-controls.tsx`, with a regression case in `web/src/pages/search.test.tsx`.

This change is present in the current source and production build. It was included in the December 5 upstream integration and remains unchanged from `de27ff50` through the deployed source revision recorded in `deploy/minapp/production.json`. The upstream sync notes did not list this feature individually, so its downstream status was difficult to verify. A missing selector for an authenticated user can also mean that the current session is anonymous or the namespace-list request has not returned data.

The deployment script checks that the built and served market route bundle contains the namespace filter. A deployment fails before old image cleanup if this check fails.

## SkillHub CLI homepage link

Commits `5e69ee3e` and `de2e7b87` point the homepage CLI links to the published CLI guide and add a direct link to the homepage hero. The links remain in the deployed bundle.

## Upstream synchronization and deployment

Keep downstream code changes as commits in `tans/skillhub` and merge upstream changes into that history. Do not replace the repository with a fresh upstream checkout or build production assets from an upstream-only tree. Before syncing, identify downstream behavior in this register and inspect the merge result for those paths. Update this register whenever a user-visible downstream behavior is introduced, changed, or retired.

The production Web deploy script builds only from the synchronized `main` checkout. It verifies the CLI link and marketplace namespace filter in both built and publicly served assets. It ignores changes limited to this deployment record when deciding whether new Web code needs deployment, so its own version-record commit does not trigger a new build.
