# monolith-java Helm chart

Reference chart for the monolith-java system and what its acceptance stage needs: PostgreSQL
(migrated by a Flyway init container), Keycloak with the shop realm, and the external systems
(the simulators in `real` mode, the WireMock stubs in `stub` mode).

Docker Compose stays the default deploy target. The chart is used by the opt-in kind path of the
acceptance stage:

```bash
gh workflow run monolith-java-acceptance-stage-docker-compose.yml -f kind=true
```

That run creates a kind cluster on the runner from `ci/kind-cluster.yaml` (which mounts the
checkout at `/shop` and maps the NodePorts to the compose host ports), loads the images into it,
and installs two releases: `shop-real` with `ci/kind-real-values.yaml` and `shop-stub` with
`ci/kind-stub-values.yaml`. The system tests then run unchanged against `localhost`. It costs
nothing beyond the GitHub-hosted runner.

The weekly `acceptance-stage-kind-weekly.yml` workflow (Sundays 05:00 UTC, or by dispatch) runs
the same kind path for every chart under `helm/`, so the opt-in path stays green.

The PostgreSQL, Keycloak and external-systems templates come from the `shop-common` library chart (`helm/shop-common`); run `helm dependency update` before `helm template` or `helm install`.

The chart reads the Keycloak realm, the migrations and the stubs from the checkout (`repoPath`),
so it targets a cluster with the repository mounted, like kind; it is not a production chart.
