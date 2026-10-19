import { dirname } from "path";
import { fileURLToPath } from "url";
import { FlatCompat } from "@eslint/eslintrc";

const __dirname = dirname(fileURLToPath(import.meta.url));
const compat = new FlatCompat({ baseDirectory: __dirname });

const eslintConfig = [
  ...compat.extends("next/core-web-vitals", "next/typescript", "prettier"),
  {
    ignores: [
      "node_modules/**",
      ".next/**",
      "out/**",
      "next-env.d.ts",
      "src/lib/api/schema.d.ts",
    ],
  },
  {
    rules: {
      // Raw HTML injection is banned project-wide (security practice)
      "react/no-danger": "error",
    },
  },
];

export default eslintConfig;
