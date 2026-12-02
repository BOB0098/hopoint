package io.github.bob0098.nodepick.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.bob0098.nodepick.R

/**
 * 开源声明页（MVP 功能表 M11，合规必需）。
 * 清单与 docs/许可证审计表.md 保持一致；许可证全文随版本完善后在此页内可打开。
 * LGPL 库（AndroidLibXrayLite）可替换方案：其 AAR 为独立文件，替换 AAR 即可替换该库，已留档。
 */
data class LicenseEntry(val component: String, val version: String, val license: String, val note: String)

val LICENSE_ENTRIES = listOf(
    LicenseEntry("Xray-core", "v26.11.9", "MPL-2.0", "核心，经 AndroidLibXrayLite 集成，未修改"),
    LicenseEntry("AndroidLibXrayLite", "v26.11.9", "LGPL-3.0", "以独立 AAR 形式链接，可替换；本应用不限制对其逆向调试"),
    LicenseEntry("hev-socks5-tunnel", "2.20.0", "MIT", "TUN 层，官方 Android AAR"),
    LicenseEntry("v2fly domain-list-community (dlc.dat)", "运行时数据", "MIT", "路由 geosite 数据，运行时覆盖 AAR 内置数据"),
    LicenseEntry("OkHttp", "4.12.0", "Apache-2.0", ""),
    LicenseEntry("Room / DataStore / AndroidX", "见构建", "Apache-2.0", ""),
    LicenseEntry("ZXing core", "3.5.3", "Apache-2.0", "二维码识别"),
    LicenseEntry("Kotlin / coroutines", "2.1.0 / 1.9.0", "Apache-2.0", ""),
)

class LicensesActivity : ComponentActivity() {
    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            NodePickTheme {
                Scaffold(
                    topBar = { TopAppBar(title = { Text(stringResource(R.string.licenses_title)) }) }
                ) { padding ->
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding)
                            .padding(16.dp)
                    ) {
                        items(LICENSE_ENTRIES) { entry ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 12.dp)
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Text(entry.component, style = MaterialTheme.typography.titleMedium)
                                    Text("版本：${entry.version} · 许可证：${entry.license}")
                                    if (entry.note.isNotEmpty()) Text(entry.note)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
