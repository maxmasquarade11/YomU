## Summary

<!-- Briefly describe what changed and why. -->

## Related issue

<!-- e.g. Closes #12 -->

## Verification

- [ ] `./gradlew :domain:testDebugUnitTest :app:testStandardDebugUnitTest` passes
- [ ] Build succeeds locally (`assembleStandardDebug` or `assembleStandardRelease -PyomuAllowDebugReleaseSigning=true`)

## Checklist

- [ ] Changes stay focused on the task
- [ ] New user-facing strings added to `base`, `ru`, and `uk` `strings.xml` (if applicable)
- [ ] Screenshots attached for UI changes (without personal data or status bar)
- [ ] Diff reviewed and understood (including any AI-assisted edits)
- [ ] No keystores, `keystore.properties`, tokens, APKs, or crash logs committed
