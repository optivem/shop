{{- define "shop-common.external-systems" -}}
{{- $name := include "shop-common.externalName" . -}}
{{- $port := ternary 8080 9000 (eq .Values.mode "stub") -}}
apiVersion: v1
kind: Service
metadata:
  name: {{ $name }}
  labels: {{- include "shop-common.labels" . | nindent 4 }}
spec:
  type: NodePort
  selector:
    app: {{ $name }}
  ports:
    - name: http
      port: {{ $port }}
      targetPort: {{ $port }}
      nodePort: {{ .Values.ports.external.node }}
---
apiVersion: apps/v1
kind: Deployment
metadata:
  name: {{ $name }}
  labels: {{- include "shop-common.labels" . | nindent 4 }}
spec:
  replicas: 1
  selector:
    matchLabels:
      app: {{ $name }}
  template:
    metadata:
      labels:
        app: {{ $name }}
    spec:
      containers:
        - name: {{ $name }}
          imagePullPolicy: {{ .Values.imagePullPolicy }}
          ports:
            - containerPort: {{ $port }}
          {{- if eq .Values.mode "stub" }}
          image: {{ .Values.externalSystems.wiremockImage }}
          args: ["--verbose", "--global-response-templating", "--max-request-journal-entries", "1000"]
          readinessProbe:
            httpGet:
              path: /erp/health
              port: {{ $port }}
            periodSeconds: 5
          volumeMounts:
            - name: stubs
              mountPath: /home/wiremock
            - name: erp-images
              mountPath: /home/wiremock/__files/erp/images
              readOnly: true
          {{- else }}
          image: {{ .Values.externalSystems.simulatorsImage }}
          readinessProbe:
            httpGet:
              path: /erp/health
              port: {{ $port }}
            periodSeconds: 5
          {{- end }}
      {{- if eq .Values.mode "stub" }}
      volumes:
        - name: stubs
          hostPath:
            path: {{ .Values.repoPath }}/external-systems/stubs
            type: Directory
        - name: erp-images
          hostPath:
            path: {{ .Values.repoPath }}/external-systems/erp-images
            type: Directory
      {{- end }}

{{- end -}}
