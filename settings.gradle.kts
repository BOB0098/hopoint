pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        flatDir { dirs("app/libs") } // libv2ray.aar / hev-socks5-tunnel.aar（不入库，按 app/libs/README.md 下载）
    }
}
rootProject.name = "NodePick"
include(":app")
