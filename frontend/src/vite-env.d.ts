/// <reference types="vite/client" />

interface ImportMetaEnv {
  /** "1" serves sample data from src/mocks instead of calling the backend. */
  readonly VITE_MOCK?: string;
}

interface ImportMeta {
  readonly env: ImportMetaEnv;
}
