# Gradle compatibility fix

This project uses Android Gradle Plugin (AGP) 8.6.1.
AGP 8.6.1 is intended to run with Gradle 8.7 and JDK 17.
Do not use Gradle 9.6 with this AGP version.

## Android Studio settings

1. Open the project.
2. Open **File > Settings > Build, Execution, Deployment > Build Tools > Gradle**.
3. Set **Gradle distribution** to **Wrapper** (recommended).
4. Set **Gradle JDK** to **JDK 17**.
5. Sync the project.

The wrapper distribution is pinned in:
`gradle/wrapper/gradle-wrapper.properties`

If Android Studio continues to use Gradle 9.6, check that it is not configured
to use a local Gradle installation instead of the project wrapper.
