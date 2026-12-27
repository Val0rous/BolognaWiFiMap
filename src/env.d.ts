/// <reference types="vite/client" />

interface ImportMetaEnv {
  readonly VITE_TILES_BASE_URL?: string;
  readonly VITE_STATS_BASE_URL?: string;
}

interface ImportMeta {
  readonly env: ImportMetaEnv;
}
