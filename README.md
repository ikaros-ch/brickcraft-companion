# Brickcraft Companion

Android app: identify LEGO parts, sets and minifigs from a photo, search by number, keep a collection of models.

## Setup

Create `local.properties` (not committed):

```
sdk.dir=C:/Users/<you>/AppData/Local/Android/Sdk
REBRICKABLE_KEY=<free key from rebrickable.com>
```

Build: `./gradlew assembleDebug` with JDK 17 (`JAVA_HOME`); Android Studio's bundled JBR is Java 25, which Gradle 8.10 cannot run on.
