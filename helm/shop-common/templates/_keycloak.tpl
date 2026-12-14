{{- define "shop-common.keycloak" -}}
apiVersion: v1
kind: Service
metadata:
  name: keycloak
  labels: {{- include "shop-common.labels" . | nindent 4 }}
spec:
  type: NodePort
  selector:
    app: keycloak
  ports:
    - name: http
      port: 8080
      targetPort: 8080
      nodePort: {{ .Values.ports.keycloak.node }}
---
apiVersion: apps/v1
kind: Deployment
metadata:
  name: keycloak
  labels: {{- include "shop-common.labels" . | nindent 4 }}
spec:
  replicas: 1
  selector:
    matchLabels:
      app: keycloak
  template:
    metadata:
      labels:
        app: keycloak
    spec:
      containers:
        - name: keycloak
          image: {{ .Values.keycloak.image }}
          imagePullPolicy: {{ .Values.imagePullPolicy }}
          args: ["start-dev", "--import-realm"]
          env:
            - { name: KC_BOOTSTRAP_ADMIN_USERNAME, value: admin }
            - { name: KC_BOOTSTRAP_ADMIN_PASSWORD, value: admin }
            - { name: KC_HOSTNAME, value: {{ include "shop-common.keycloakPublicUrl" . | quote }} }
            - { name: KC_HOSTNAME_BACKCHANNEL_DYNAMIC, value: "true" }
            - { name: KC_HTTP_ENABLED, value: "true" }
            - { name: KC_HEALTH_ENABLED, value: "true" }
            # Cap the heap: test runs create and delete a user per test.
            - { name: JAVA_OPTS_KC_HEAP, value: "-Xms256m -Xmx1g" }
          ports:
            - containerPort: 8080
            - containerPort: 9000
          readinessProbe:
            httpGet:
              path: /health/ready
              port: 9000
            initialDelaySeconds: 20
            periodSeconds: 5
            failureThreshold: 60
          volumeMounts:
            - name: realm
              mountPath: /opt/keycloak/data/import/shop-realm.json
              readOnly: true
      volumes:
        - name: realm
          hostPath:
            path: {{ .Values.repoPath }}/docker/keycloak/shop-realm.json
            type: File

{{- end -}}
