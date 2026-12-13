plugins {
  alias(libs.plugins.android.application) apply false
  alias(libs.plugins.android.library) apply false
  alias(libs.plugins.kotlin.android) apply false
  alias(libs.plugins.kotlin.compose) apply false
  alias(libs.plugins.google.devtools.ksp) apply false
  alias(libs.plugins.kotlin.serialization) apply false
}

// Valores que el modulo del motor (BlackBox/Bcore) espera en rootProject.ext
extra["compileSdkVersion"] = 35
extra["targetSdkVersion"] = 28
extra["minSdk"] = 21
extra["versionCode"] = 460
extra["versionName"] = "4.7.1"
extra["xVersion"] = "1.1.0"
extra["hiddenApiBypass"] = "4.3"
