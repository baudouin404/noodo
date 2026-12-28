// Configuration Jest pour tester les composants et services Angular (jest-preset-angular).
module.exports = {
  preset: 'jest-preset-angular',
  // Fichier executable avant chaque suite (polyfills + jest-dom).
  setupFilesAfterEnv: ['<rootDir>/setup-jest.ts'],
  testPathIgnorePatterns: ['<rootDir>/node_modules/', '<rootDir>/dist/', '<rootDir>/e2e/'],
  // Transpilation TypeScript/HTML/SVG via le preset Angular.
  transform: {
    '^.+\\.(ts|mjs|js|html)$': [
      'jest-preset-angular',
      {
        tsconfig: '<rootDir>/tsconfig.spec.json',
        stringifyContentPathRegex: '\\.(html|svg)$',
      },
    ],
  },
};
