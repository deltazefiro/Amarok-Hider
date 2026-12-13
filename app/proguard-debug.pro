# Android Studio's Run Preview invokes these methods by name, including repeated @Preview annotations.
-keepclasseswithmembers class deltazero.amarok.** {
    @androidx.compose.ui.tooling.preview.Preview* <methods>;
}
