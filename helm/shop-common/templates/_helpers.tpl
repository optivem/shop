{{/* Shared helpers of the shop kind charts. */}}
{{/* Service name of the external systems: simulators (real) or WireMock stubs (stub). */}}
{{- define "shop-common.externalName" -}}
{{- if eq .Values.mode "stub" -}}external-system-stubs{{- else -}}external-system-simulators{{- end -}}
{{- end -}}

{{/* In-cluster base URL of the external systems. */}}
{{- define "shop-common.externalUrl" -}}
{{- if eq .Values.mode "stub" -}}http://external-system-stubs:8080{{- else -}}http://external-system-simulators:9000{{- end -}}
{{- end -}}

{{/* Keycloak URL as the browser and the system tests see it (also the token issuer). */}}
{{- define "shop-common.keycloakPublicUrl" -}}
http://localhost:{{ .Values.ports.keycloak.host }}
{{- end -}}

{{- define "shop-common.labels" -}}
app.kubernetes.io/part-of: shop
app.kubernetes.io/instance: {{ .Release.Name }}
shop/mode: {{ .Values.mode }}
{{- end -}}
