{{/* Service name of the external systems: simulators (real) or WireMock stubs (stub). */}}
{{- define "monolith-java.externalName" -}}
{{- if eq .Values.mode "stub" -}}external-system-stubs{{- else -}}external-system-simulators{{- end -}}
{{- end -}}

{{/* In-cluster base URL of the external systems. */}}
{{- define "monolith-java.externalUrl" -}}
{{- if eq .Values.mode "stub" -}}http://external-system-stubs:8080{{- else -}}http://external-system-simulators:9000{{- end -}}
{{- end -}}

{{/* Keycloak URL as the browser and the system tests see it (also the token issuer). */}}
{{- define "monolith-java.keycloakPublicUrl" -}}
http://localhost:{{ .Values.ports.keycloak.host }}
{{- end -}}

{{- define "monolith-java.labels" -}}
app.kubernetes.io/part-of: shop
app.kubernetes.io/instance: {{ .Release.Name }}
shop/mode: {{ .Values.mode }}
{{- end -}}
