# Keep application entry points and Hilt-generated classes discoverable.
-keep class dagger.hilt.** { *; }
-keep class javax.inject.** { *; }
-dontwarn javax.annotation.**
