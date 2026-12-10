import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

/*
 * Firma de release: las credenciales viven en keystore.properties (ignorado por Git).
 * Si el fichero no existe (clon limpio, CI), el build sigue funcionando sin firmar.
 */
val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.isFile) {
        keystorePropertiesFile.inputStream().use { load(it) }
    }
}
val releaseStoreFile = keystoreProperties.getProperty("storeFile")
    ?.takeIf { it.isNotBlank() }
    ?.let { rootProject.file(it) }
val hasReleaseKeystore = releaseStoreFile != null && releaseStoreFile.isFile

android {
    namespace = "com.ryuhei.eclipse"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.ryuhei.eclipse"
        minSdk = 26
        targetSdk = 37
        versionCode = 2
        versionName = "1.0.1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (hasReleaseKeystore) {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        release {
            if (hasReleaseKeystore) {
                signingConfig = signingConfigs.getByName("release")
            }
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
}

// ---------------------------------------------------------------------------
// Privacidad: el manifiesto fusionado no puede declarar permisos de red.
// Se ejecuta antes de assemble<Variante> y de check.
// ---------------------------------------------------------------------------
androidComponents {
    onVariants { variant ->
        val variantName = variant.name.replaceFirstChar { it.uppercase() }
        val variantId = variant.name
        val manifestTaskName = "process${variantName}Manifest"
        val mergedManifest = layout.buildDirectory.file(
            "intermediates/merged_manifests/$variantId/$manifestTaskName/AndroidManifest.xml"
        )

        val verifyNetworkTask = tasks.register("verify${variantName}NoNetworkPermissions") {
            group = "verification"
            description = "Falla si el manifiesto fusionado de $variantId declara permisos de red."
            dependsOn(manifestTaskName)
            inputs.file(mergedManifest)

            doLast {
                val manifestFile = mergedManifest.get().asFile
                if (!manifestFile.isFile) {
                    throw GradleException("No se encontró el manifiesto fusionado: $manifestFile")
                }

                val factory = javax.xml.parsers.DocumentBuilderFactory.newInstance()
                factory.isNamespaceAware = true
                val document = factory.newDocumentBuilder().parse(manifestFile)
                val nodes = document.getElementsByTagName("uses-permission")
                val declared = buildSet {
                    for (index in 0 until nodes.length) {
                        val element = nodes.item(index) as? org.w3c.dom.Element ?: continue
                        val name = element.getAttributeNS(
                            "http://schemas.android.com/apk/res/android",
                            "name"
                        )
                        if (name.isNotBlank()) add(name)
                    }
                }

                val forbidden = listOf(
                    "android.permission.INTERNET",
                    "android.permission.ACCESS_NETWORK_STATE"
                )
                val found = forbidden.filter { it in declared }
                if (found.isNotEmpty()) {
                    throw GradleException(
                        "Permisos de red prohibidos en ${manifestFile.absolutePath}: " +
                            found.joinToString()
                    )
                }
                logger.lifecycle("Sin permisos de red en $variantId: OK")
            }
        }

        tasks.matching { it.name == "assemble$variantName" || it.name == "check" }
            .configureEach { dependsOn(verifyNetworkTask) }
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.datastore.preferences)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.tooling.preview)
}