# Cloud Run Keycloak, shared by every variant and stage. The realms carry every variant's deployed
# URLs, because --import-realm skips a realm that already exists, so URLs added later would never
# take effect. A new realm in the import dir is imported, so a stage that needs URLs gets its own realm:
#   shop       acceptance, with the password-grant test client and test users
#   shop-qa    QA, same clients and users
#   shop-prod  production: SPA client only, no test users, checked below so it can't regress
# Import files must be named <realm>-realm.json.
#
# The URLs hold ${SYSTEM} and ${RUN_APP_SUFFIX} placeholders, which Keycloak resolves from the
# container's environment when it imports the realms. So the image has no project details in it:
# one public image (ghcr.io/<owner>/<repo>/shop-keycloak) serves every project and scaffold.
# Runtime env: SYSTEM, RUN_APP_SUFFIX (<project-number>.<region>.run.app); see deploy-keycloak.
# Build context: docker/keycloak. Local compose keeps using the stock image with shop-realm.json.
FROM alpine:3.24@sha256:f59abe656b692d901e184be3445e084786602108599d2a51d229c0f5a48c71bf AS realm
RUN apk add --no-cache jq
COPY shop-realm.json redirects.jq acceptance-realm.jq stage-realm.jq prod-realm.jq prod-realm-check.jq /
# Single quotes: the placeholders go into the realm files literally.
RUN jq -L / --arg system '${SYSTEM}' --arg suffix '${RUN_APP_SUFFIX}' \
      -f /acceptance-realm.jq /shop-realm.json > /realm.json
RUN jq -L / --arg realm shop-qa --arg stage qa --arg system '${SYSTEM}' --arg suffix '${RUN_APP_SUFFIX}' \
      -f /stage-realm.jq /shop-realm.json > /realm-qa.json
RUN jq -L / --arg realm shop-prod --arg stage production --arg system '${SYSTEM}' --arg suffix '${RUN_APP_SUFFIX}' \
      -f /stage-realm.jq /shop-realm.json | jq -f /prod-realm.jq > /realm-prod.json \
    && jq -e -f /prod-realm-check.jq /realm-prod.json

# KC_CACHE=local: Cloud Run runs exactly one instance (deploy-keycloak: --max-instances 1), so the default
# clustered cache only makes each cold start join a JGroups cluster through the database (jdbc-ping), alone,
# which dragged out the 26.8 bootstrap (REL #107). Build-time option, so it is set before kc.sh build.
FROM quay.io/keycloak/keycloak:26.8.2-5@sha256:8671e6d0c04be1cbad611282a4f01180c548af08a2b028686b00245e90c24406 AS builder
ENV KC_DB=postgres \
    KC_HEALTH_ENABLED=true \
    KC_CACHE=local
RUN /opt/keycloak/bin/kc.sh build

FROM quay.io/keycloak/keycloak:26.8.2-5@sha256:8671e6d0c04be1cbad611282a4f01180c548af08a2b028686b00245e90c24406
COPY --from=builder /opt/keycloak/ /opt/keycloak/
COPY --from=realm /realm.json /opt/keycloak/data/import/shop-realm.json
COPY --from=realm /realm-qa.json /opt/keycloak/data/import/shop-qa-realm.json
COPY --from=realm /realm-prod.json /opt/keycloak/data/import/shop-prod-realm.json
ENV KC_DB=postgres \
    KC_CACHE=local \
    KC_HTTP_ENABLED=true \
    KC_PROXY_HEADERS=xforwarded \
    KC_HOSTNAME_BACKCHANNEL_DYNAMIC=true
EXPOSE 8080
ENTRYPOINT ["/opt/keycloak/bin/kc.sh"]
CMD ["start", "--optimized", "--import-realm"]
