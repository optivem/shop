/// <reference types="vite/client" />

interface ImportMetaEnv {
  /** Local Keycloak the Vite dev server signs in against (gh optivem system start --ui-dev); unset means http://localhost:8191. */
  readonly VITE_KEYCLOAK_URL?: string;
}
