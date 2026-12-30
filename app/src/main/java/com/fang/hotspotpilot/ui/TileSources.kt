package com.fang.hotspotpilot.ui

import com.fang.hotspotpilot.data.Store
import org.osmdroid.tileprovider.tilesource.ITileSource
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.MapTileIndex

object TileSources {
    fun create(provider: Int): ITileSource =
        if (provider == Store.MAP_OSM) TileSourceFactory.MAPNIK else GaodeTileSource()
}

class GaodeTileSource : OnlineTileSourceBase(
    "Gaode",
    3,
    18,
    256,
    "",
    arrayOf("https://webrd01.is.autonavi.com/appmaptile?lang=zh_cn&size=1&scale=1&style=8"),
    "© 高德地图"
) {
    override fun getTileURLString(pMapTileIndex: Long): String {
        val z = MapTileIndex.getZoom(pMapTileIndex)
        val x = MapTileIndex.getX(pMapTileIndex)
        val y = MapTileIndex.getY(pMapTileIndex)
        return getBaseUrl() + "&x=$x&y=$y&z=$z"
    }
}
