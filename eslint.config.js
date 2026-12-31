import js from "@eslint/js";
import globals from "globals";

export default [
  { ignores: ["build/**", "target/**", "ios/DerivedData/**"] },
  js.configs.recommended,
  { files: ["web/static/game.js"], languageOptions: { globals: { createWorldRenderer: "readonly" } } },
  { files: ["**/*.mjs", "eslint.config.js"], languageOptions: { globals: globals.nodeBuiltin } },
  {
    files: ["web/test.mjs", "web/recovery.test.mjs"],
    languageOptions: { globals: {
      ...globals.browser, labels: "readonly", rooms: "readonly", outpost: "readonly",
      lastGameSocket: "readonly", connection: "readonly",
    } },
  },
  {
    rules: {
      "eqeqeq": ["error", "always", { null: "ignore" }],
      "no-empty": ["error", { allowEmptyCatch: true }],
      "no-var": "error",
      "prefer-const": "error",
      "no-throw-literal": "error",
      "no-async-promise-executor": "error",
      "no-implicit-coercion": ["error", { boolean: false }],
      "no-unused-vars": ["error", { argsIgnorePattern: "^_", caughtErrorsIgnorePattern: "^_" }],
    },
  },
  {
    files: ["web/static/*.js"],
    languageOptions: {
      sourceType: "script",
      globals: { ...globals.browser, TeaVM: "readonly", protobuf: "readonly", outpost: "readonly", rooms: "readonly" },
    },
  },
];
