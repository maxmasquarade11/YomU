object AndroidConfig {
    // AGP 9 supports the minor-version SDK scheme: compile against Android 17.2 (API 37.2),
    // which is what the current androidx/Compose/Coil artifacts declare in their AAR metadata.
    const val compileSdk = "android-37.2"

    // Must stay >= 24 (26 matches Mihon, the host extensions are built and tested against).
    // Below API 24 D8/R8 desugars Java 8 default interface methods: the body is moved into a
    // synthetic `$-CC` class and the interface method itself is left abstract in our dex. That
    // silently breaks every extension whose kotlinx-serialization `$serializer` classes rely on
    // the JVM default `GeneratedSerializer.typeParametersSerializers()` from the host runtime
    // (kotlinx-serialization >= 1.8.0 no longer emits DefaultImpls bridges for it) - they die
    // with AbstractMethodError on the first decode. Extensions are separate dex files, so R8 can
    // never add forwarding methods to them; the only fix is not desugaring in the first place.
    const val minSdk = 26

    const val targetSdk = 35
    const val ndk = "27.2.12479018"
}
