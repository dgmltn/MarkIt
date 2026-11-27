#!/usr/bin/env bash
# Prints the latest stable (no alpha/beta/rc/dev/eap) version of every dependency in the catalog.
set -euo pipefail

google="https://dl.google.com/android/maven2"
central="https://repo1.maven.org/maven2"
portal="https://plugins.gradle.org/m2"

latest() {
    local repo=$1 group=$2 artifact=$3
    local url="$repo/${group//.//}/$artifact/maven-metadata.xml"
    local version
    version=$(curl -fsSL "$url" | grep -o '<version>[^<]*</version>' | sed 's/<[^>]*>//g' \
        | grep -v -i -E 'alpha|beta|rc|dev|eap|snapshot|m[0-9]+$' | sort -V | tail -1)
    printf '%-55s %s\n' "$group:$artifact" "$version"
}

latest "$google" com.android.tools.build gradle
latest "$central" org.jetbrains.kotlin kotlin-gradle-plugin
latest "$central" org.jetbrains.kotlin kotlin-serialization
latest "$central" org.jetbrains.kotlin.plugin.compose org.jetbrains.kotlin.plugin.compose.gradle.plugin
latest "$portal" com.ncorti.ktfmt.gradle com.ncorti.ktfmt.gradle.gradle.plugin
latest "$portal" io.gitlab.arturbosch.detekt io.gitlab.arturbosch.detekt.gradle.plugin
latest "$central" io.nlopez.compose.rules detekt
latest "$google" androidx.compose compose-bom
latest "$google" androidx.activity activity-compose
latest "$google" androidx.lifecycle lifecycle-viewmodel-compose
latest "$google" androidx.core core-ktx
latest "$google" androidx.exifinterface exifinterface
latest "$google" androidx.test.ext junit
latest "$google" androidx.test.espresso espresso-core
latest "$google" androidx.test runner
latest "$central" io.insert-koin koin-core
latest "$central" io.insert-koin koin-android
latest "$central" io.insert-koin koin-compose
latest "$central" io.insert-koin koin-compose-viewmodel
latest "$central" org.jetbrains.kotlinx kotlinx-collections-immutable
latest "$central" org.jetbrains.kotlinx kotlinx-coroutines-core
latest "$central" org.jetbrains.kotlinx kotlinx-coroutines-test
latest "$central" org.jetbrains.kotlinx kotlinx-serialization-json
latest "$central" co.touchlab kermit
latest "$central" co.touchlab kermit-android
latest "$central" junit junit
