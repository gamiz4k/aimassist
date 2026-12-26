cat >> gradle.properties <<'EOF'
android.useAndroidX=true
android.suppressUnsupportedCompileSdk=35
org.gradle.jvmargs=-Xmx2048m
EOF

git add build.gradle.kts gradle.properties
git commit -m "bump AGP to 8.6.0"
git push
