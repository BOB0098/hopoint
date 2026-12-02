package io.github.bob0098.nodepick.ui

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import io.github.bob0098.nodepick.vpn.NodePickVpnService

/** 快捷设置磁贴（MVP 功能表 M6）：点击启停 VPN。骨架实现，状态与服务状态同步在联调时补。 */
class NodePickTileService : TileService() {
    override fun onClick() {
        super.onClick()
        // TODO(联调): 读取真实连接状态后切换；当前仅做占位切换
        NodePickVpnService.start(this)
        qsTile?.let {
            it.state = Tile.STATE_ACTIVE
            it.updateTile()
        }
    }
}
