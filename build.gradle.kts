// NodePick 根构建脚本：只声明插件版本，各模块自行 apply
plugins {
    id("com.android.application") version "8.7.3" apply false
    id("org.jetbrains.kotlin.android") version "2.1.0" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.1.0" apply false
    // KSP 版本必须与 Kotlin 版本严格对齐（2.1.0 -> 2.1.0-1.0.29），否则 Room 注解处理会失败
    id("com.google.devtools.ksp") version "2.1.0-1.0.29" apply false
}
