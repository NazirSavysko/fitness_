import js from '@eslint/js';
import globals from 'globals';
import reactHooks from 'eslint-plugin-react-hooks';
import reactRefresh from 'eslint-plugin-react-refresh';
import tseslint from 'typescript-eslint';

export default tseslint.config(
  { ignores: ['dist', 'coverage', 'src/shared/api/schema.ts', 'dev-dist'] },
  {
    extends: [js.configs.recommended, ...tseslint.configs.recommendedTypeChecked],
    files: ['**/*.{ts,tsx}'],
    languageOptions: {
      ecmaVersion: 2022,
      globals: globals.browser,
      parserOptions: {
        project: ['./tsconfig.app.json', './tsconfig.node.json', './tsconfig.e2e.json'],
        tsconfigRootDir: import.meta.dirname,
      },
    },
    plugins: {
      'react-hooks': reactHooks,
      'react-refresh': reactRefresh,
    },
    rules: {
      ...reactHooks.configs.recommended.rules,
      'react-refresh/only-export-components': ['warn', { allowConstantExport: true }],
      '@typescript-eslint/consistent-type-imports': 'error',

      // docs/24 §24.8: units are converted in one layer and dates formatted in one layer.
      // Anything else importing them by relative path is the beginning of a second one.
      'no-restricted-imports': [
        'error',
        {
          patterns: [
            {
              group: ['**/shared/units/*', '!**/shared/units/index'],
              message:
                'Import the units layer through its index. Conversions live in one place (docs/24 §24.4 item 9).',
            },
            {
              group: ['**/shared/datetime/*', '!**/shared/datetime/index'],
              message:
                'Import the date layer through its index. Formatting lives in one place (docs/24 §24.4 item 10).',
            },
          ],
        },
      ],
    },
  },
  {
    // A context provider exporting its own `use…` hook beside it is the shape React itself
    // documents. Fast refresh cannot tell that apart from a stray helper, so it warns on every
    // provider in the application; the warning is noise here, not a finding.
    files: ['**/*Provider.tsx'],
    rules: { 'react-refresh/only-export-components': 'off' },
  },
  {
    files: ['**/*.test.{ts,tsx}', 'src/test/**/*.{ts,tsx}'],
    rules: {
      '@typescript-eslint/no-unsafe-assignment': 'off',
      '@typescript-eslint/no-unsafe-member-access': 'off',
    },
  },
  {
    files: ['vite.config.ts', 'tailwind.config.js', 'postcss.config.js', 'eslint.config.js'],
    languageOptions: { globals: globals.node },
    ...tseslint.configs.disableTypeChecked,
  },
);
