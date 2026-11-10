import js from '@eslint/js'
import ts from 'typescript-eslint'
import vue from 'eslint-plugin-vue'
import globals from 'globals'
export default ts.config({ ignores: ['dist/**', 'node_modules/**'] }, js.configs.recommended, ...ts.configs.recommended, ...vue.configs['flat/recommended'], { files: ['scripts/*.cjs'], languageOptions: { globals: globals.node }, rules: { '@typescript-eslint/no-require-imports': 'off' } }, { files: ['**/*.{ts,vue}'], languageOptions: { globals: globals.browser, parserOptions: { parser: ts.parser } }, rules: { 'vue/multi-word-component-names': 'off', 'vue/max-attributes-per-line': 'off', 'vue/html-singleline-element-content-newline': 'off', 'vue/html-self-closing': 'off' } })
